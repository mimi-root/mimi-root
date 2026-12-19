#ifndef MIMI_COMMON_H
#define MIMI_COMMON_H

#include <stdint.h>

#ifndef ROOTD_SOCKET_PATH
#define ROOTD_SOCKET_PATH "/dev/socket/rootd.sock"
#endif

#ifndef ROOTD_MODULE_DIR
#define ROOTD_MODULE_DIR "/data/adb/modules/mimi"
#endif

#define ROOTD_MAX_CMD 256

#define DECISION_DENY 0
#define DECISION_ALLOW 1

#define EXIT_DENIED 126

/*
 * One SOCK_SEQPACKET datagram carries exactly one rootd_request.
 * uid is only informational; the daemon uses SO_PEERCRED instead.
 */
struct rootd_request {
    int32_t uid;
    int32_t target_uid;
    char cmd[ROOTD_MAX_CMD];
};

struct rootd_response {
    int32_t decision;
    int32_t exit_code;
};

#endif /* MIMI_COMMON_H */
