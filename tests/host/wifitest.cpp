// SPDX-License-Identifier: GPL-3.0-or-later

// Runs with the NDK on arm64. Exercise the Android wire format and Darwin's Wi-Fi
// queries at opposite ends of the bridge, including a handover and socket loss.
#include <poll.h>
#include <pthread.h>
#include <sys/socket.h>
#include <thread>
#include <unistd.h>

#include <array>
#include <cstdio>
#include <cstdlib>
#include <cstring>

#include "../../kernel/hostlink.h"
#include "../../kernel/shm.h"
#include "../../kernel/wifi.h"

namespace idroid {
int create_host_thread(pthread_t* t, const pthread_attr_t* a, void* (*f)(void*), void* arg) {
  return pthread_create(t, a, f, arg);
}
namespace trap {
// Pointers passed by this test are host buffers, in place of mapped guest memory.
bool copy_in(void* dst, uint64_t src, size_t n) {
  if (!src) return false;
  memcpy(dst, reinterpret_cast<const void*>(src), n);
  return true;
}
bool copy_out(uint64_t dst, const void* src, size_t n) {
  if (!dst) return false;
  memcpy(reinterpret_cast<void*>(dst), src, n);
  return true;
}
}
}

using namespace idroid;
static void check(bool passed, const char* what) {
  if (!passed) { fprintf(stderr, "FAIL: %s\n", what); exit(1); }
  printf("ok: %s\n", what);
}

static bool wait_ssid(const char* expected) {
  struct Query {
    char name[16] = "en0";
    int32_t type = 1, value = 0;
    uint32_t length = 32;
    uint64_t data = 0;
  };
  static_assert(sizeof(Query) == 40);
  for (int i = 0; i < 100; ++i) {
    char ssid[33]{};
    Query req;
    req.data = reinterpret_cast<uint64_t>(ssid);
    trap::Sys out;
    bool handled = wifi::handle_ioctl(-1, 0xc02869c9, reinterpret_cast<uint64_t>(&req), &out);
    if (expected ? (handled && !out.err && req.length == strlen(expected) && !strcmp(ssid, expected))
                 : (handled && out.err && !wifi::associated())) return true;
    usleep(10000);
  }
  return false;
}

int main() {
  shm::init();
  wifi::init();
  check(wifi::enabled() && !wifi::associated(), "radio starts without an association");
  int pair[2];
  check(socketpair(AF_UNIX, SOCK_STREAM, 0, pair) == 0, "private host stream");
  int host = pair[0];
  std::thread reader([&] { hostlink::read_wifi(pair[1]); close(pair[1]); });
  int ev = wifi::open_kev_socket();
  uint32_t filter[3] = {1, 1, 2};  // network/data-link
  trap::Sys result;
  check(ev >= 0 && wifi::set_kev_filter(ev, reinterpret_cast<uint64_t>(filter), &result) && !result.err,
        "subscribe to link events");
  // Same packed little-endian bytes as WifiLink.java. Split the frame across writes.
  std::array<unsigned char, 88> frame{};
  memcpy(frame.data(), "IDWF", 4);
  frame[4] = frame[8] = 1;
  frame[36] = 5;
  memcpy(frame.data() + 40, "North", 5);
  check(write(host, frame.data(), 3) == 3 && write(host, frame.data() + 3, 85) == 85, "fragmented report");
  check(wait_ssid("North") && wifi::functional_type() == 3, "guest sees SSID and Wi-Fi transport");
  pollfd ready{ev, POLLIN, 0};
  uint8_t event[96];
  check(poll(&ready, 1, 1000) == 1 && read(ev, event, sizeof event) >= 24 && event[20] == 13,
        "guest receives link-up event");
  memcpy(frame.data() + 40, "South", 5);
  check(write(host, frame.data(), frame.size()) == (ssize_t)frame.size() && wait_ssid("South"), "roam to new SSID");
  frame[8] = frame[36] = 0;
  check(write(host, frame.data(), frame.size()) == (ssize_t)frame.size() && wait_ssid(nullptr)
        && wifi::functional_type() == 0, "disconnect clears guest Wi-Fi");
  frame[8] = 1;
  frame[36] = 5;
  check(write(host, frame.data(), frame.size()) == (ssize_t)frame.size() && wait_ssid("South"), "reconnect");
  close(host);
  check(wait_ssid(nullptr), "lost Android bridge clears stale association");
  wifi::on_fd_closed(ev);
  close(ev);
  reader.join();
  return 0;
}
