#define _GNU_SOURCE

#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static jint throw_runtime_exception(JNIEnv* env, const char* prefix, int err) {
    char msg[256];
    if (err != 0) {
        snprintf(msg, sizeof(msg), "%s: %s (errno=%d)", prefix, strerror(err), err);
    } else {
        snprintf(msg, sizeof(msg), "%s", prefix);
    }
    jclass ex_class = (*env)->FindClass(env, "java/lang/RuntimeException");
    if (ex_class != NULL) {
        (*env)->ThrowNew(env, ex_class, msg);
    }
    return -1;
}

static void free_str_array(char** arr) {
    if (arr == NULL) return;
    for (char** p = arr; *p != NULL; ++p) {
        free(*p);
    }
    free(arr);
}

static char** copy_string_array(JNIEnv* env, jobjectArray jarr) {
    if (jarr == NULL) return NULL;
    jsize len = (*env)->GetArrayLength(env, jarr);
    char** out = (char**)calloc((size_t)len + 1, sizeof(char*));
    if (out == NULL) return NULL;

    for (jsize i = 0; i < len; ++i) {
        jstring jstr = (jstring)(*env)->GetObjectArrayElement(env, jarr, i);
        if (jstr == NULL) {
            free_str_array(out);
            return NULL;
        }
        const char* utf = (*env)->GetStringUTFChars(env, jstr, NULL);
        if (utf == NULL) {
            (*env)->DeleteLocalRef(env, jstr);
            free_str_array(out);
            return NULL;
        }
        out[i] = strdup(utf);
        (*env)->ReleaseStringUTFChars(env, jstr, utf);
        (*env)->DeleteLocalRef(env, jstr);
        if (out[i] == NULL) {
            free_str_array(out);
            return NULL;
        }
    }
    out[len] = NULL;
    return out;
}

static void reset_child_signals(void) {
    sigset_t all_sigs;
    sigfillset(&all_sigs);
    sigprocmask(SIG_UNBLOCK, &all_sigs, NULL);

    static const int kDefaultSignals[] = {
        SIGHUP, SIGINT, SIGQUIT, SIGPIPE, SIGTERM,
        SIGTSTP, SIGTTIN, SIGTTOU, SIGCHLD
    };
    size_t count = sizeof(kDefaultSignals) / sizeof(kDefaultSignals[0]);
    for (size_t i = 0; i < count; ++i) {
        signal(kDefaultSignals[i], SIG_DFL);
    }
}

static void close_inherited_fds(void) {
    DIR* self_dir = opendir("/proc/self/fd");
    if (self_dir != NULL) {
        int dir_fd = dirfd(self_dir);
        struct dirent* entry;
        while ((entry = readdir(self_dir)) != NULL) {
            char* end = NULL;
            long fd = strtol(entry->d_name, &end, 10);
            if (end != entry->d_name && *end == '\0' && fd > 2 && (int)fd != dir_fd) {
                close((int)fd);
            }
        }
        closedir(self_dir);
    } else {
        for (int fd = 3; fd < 1024; ++fd) {
            close(fd);
        }
    }
}

JNIEXPORT jint JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeCreateSubprocess(
    JNIEnv* env,
    jclass clazz,
    jstring jcmd,
    jstring jcwd,
    jobjectArray jargs,
    jobjectArray jenv_vars,
    jintArray jpid_out,
    jint rows,
    jint cols
) {
    (void)clazz;
    if (jcmd == NULL || jpid_out == NULL || (*env)->GetArrayLength(env, jpid_out) < 1) {
        return throw_runtime_exception(env, "Invalid PTY subprocess arguments", 0);
    }

    char* cmd = NULL;
    char* cwd = NULL;
    char** argv = NULL;
    char** envp = NULL;
    int ptm = -1;

    const char* cmd_utf = (*env)->GetStringUTFChars(env, jcmd, NULL);
    if (cmd_utf == NULL) {
        return throw_runtime_exception(env, "Failed to read command string", 0);
    }
    cmd = strdup(cmd_utf);
    (*env)->ReleaseStringUTFChars(env, jcmd, cmd_utf);
    if (cmd == NULL) {
        return throw_runtime_exception(env, "Out of memory copying command", ENOMEM);
    }

    if (jcwd != NULL) {
        const char* cwd_utf = (*env)->GetStringUTFChars(env, jcwd, NULL);
        if (cwd_utf == NULL) {
            free(cmd);
            return throw_runtime_exception(env, "Failed to read cwd string", 0);
        }
        cwd = strdup(cwd_utf);
        (*env)->ReleaseStringUTFChars(env, jcwd, cwd_utf);
        if (cwd == NULL) {
            free(cmd);
            return throw_runtime_exception(env, "Out of memory copying cwd", ENOMEM);
        }
    }

    if (jargs != NULL && (*env)->GetArrayLength(env, jargs) > 0) {
        argv = copy_string_array(env, jargs);
        if (argv == NULL) {
            free(cmd);
            free(cwd);
            return throw_runtime_exception(env, "Failed to copy argv array", ENOMEM);
        }
    } else {
        argv = (char**)calloc(2, sizeof(char*));
        if (argv == NULL) {
            free(cmd);
            free(cwd);
            return throw_runtime_exception(env, "Out of memory allocating argv", ENOMEM);
        }
        argv[0] = strdup(cmd);
        argv[1] = NULL;
        if (argv[0] == NULL) {
            free_str_array(argv);
            free(cmd);
            free(cwd);
            return throw_runtime_exception(env, "Out of memory duplicating argv[0]", ENOMEM);
        }
    }

    if (jenv_vars != NULL && (*env)->GetArrayLength(env, jenv_vars) > 0) {
        envp = copy_string_array(env, jenv_vars);
        if (envp == NULL) {
            free_str_array(argv);
            free(cmd);
            free(cwd);
            return throw_runtime_exception(env, "Failed to copy envp array", ENOMEM);
        }
    }

    ptm = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (ptm < 0) {
        int saved = errno;
        free_str_array(envp);
        free_str_array(argv);
        free(cmd);
        free(cwd);
        return throw_runtime_exception(env, "open(/dev/ptmx) failed", saved);
    }

    char devname[128];
    if (grantpt(ptm) != 0 || unlockpt(ptm) != 0 || ptsname_r(ptm, devname, sizeof(devname)) != 0) {
        int saved = errno;
        close(ptm);
        free_str_array(envp);
        free_str_array(argv);
        free(cmd);
        free(cwd);
        return throw_runtime_exception(env, "grantpt/unlockpt/ptsname_r failed", saved);
    }

    struct termios tios;
    if (tcgetattr(ptm, &tios) == 0) {
        tios.c_iflag |= ICRNL;
#ifdef IUTF8
        tios.c_iflag |= IUTF8;
#endif
        tios.c_iflag &= ~(IXON | IXOFF | ISTRIP);
        tios.c_oflag |= (OPOST | ONLCR);
        tios.c_lflag |= (ISIG | ICANON | ECHO | ECHOE | ECHOK | ECHOCTL | ECHOKE);
        tios.c_cc[VERASE] = 0x7f;
        tios.c_cc[VINTR] = 0x03;
        tios.c_cc[VEOF] = 0x04;
        tios.c_cc[VSUSP] = 0x1a;
        tcsetattr(ptm, TCSANOW, &tios);
    }

    unsigned short safe_rows = (rows > 0 && rows <= 1000) ? (unsigned short)rows : 24;
    unsigned short safe_cols = (cols > 0 && cols <= 1000) ? (unsigned short)cols : 80;
    struct winsize sz;
    memset(&sz, 0, sizeof(sz));
    sz.ws_row = safe_rows;
    sz.ws_col = safe_cols;
    ioctl(ptm, TIOCSWINSZ, &sz);

    pid_t pid = fork();
    if (pid < 0) {
        int saved = errno;
        close(ptm);
        free_str_array(envp);
        free_str_array(argv);
        free(cmd);
        free(cwd);
        return throw_runtime_exception(env, "fork() failed", saved);
    }

    if (pid == 0) {
        reset_child_signals();
        close(ptm);

        if (setsid() < 0) {
            _exit(126);
        }

        // Open slave PTY without O_NOCTTY so it becomes the controlling terminal
        int pts = open(devname, O_RDWR);
        if (pts < 0) {
            _exit(126);
        }
        ioctl(pts, TIOCSCTTY, 0);

        if (dup2(pts, STDIN_FILENO) < 0 ||
            dup2(pts, STDOUT_FILENO) < 0 ||
            dup2(pts, STDERR_FILENO) < 0) {
            _exit(126);
        }
        if (pts > STDERR_FILENO) {
            close(pts);
        }

        close_inherited_fds();

        clearenv();
        if (envp != NULL) {
            for (char** p = envp; *p != NULL; ++p) {
                putenv(*p);
            }
        }

        if (cwd != NULL && cwd[0] != '\0') {
            if (chdir(cwd) != 0) {
                if (chdir("/") != 0) {
                    /* ignore */
                }
            }
        }

        execvp(cmd, argv);
        dprintf(STDERR_FILENO, "exec(%s) failed: %s\r\n", cmd, strerror(errno));
        _exit(127);
    }

    free_str_array(envp);
    free_str_array(argv);
    free(cmd);
    free(cwd);

    jint pid_jint = (jint)pid;
    (*env)->SetIntArrayRegion(env, jpid_out, 0, 1, &pid_jint);
    return (jint)ptm;
}

JNIEXPORT jint JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeRead(
    JNIEnv* env,
    jclass clazz,
    jint fd,
    jbyteArray jbuffer,
    jint offset,
    jint length
) {
    (void)clazz;
    if (fd < 0 || jbuffer == NULL || offset < 0 || length <= 0) {
        return -1;
    }
    jsize buf_len = (*env)->GetArrayLength(env, jbuffer);
    if (offset >= buf_len || length > buf_len - offset) {
        return -1;
    }

    struct pollfd pfd;
    pfd.fd = (int)fd;
    pfd.events = POLLIN;
    pfd.revents = 0;

    int pr;
    do {
        pr = poll(&pfd, 1, 200);
    } while (pr < 0 && errno == EINTR);

    if (pr == 0) {
        return 0; // Poll timeout so close() cannot deadlock
    }
    if (pr < 0 || (pfd.revents & POLLNVAL) != 0) {
        return -1;
    }

    jbyte stack_buf[4096];
    jint to_read = length;
    if (to_read > (jint)sizeof(stack_buf)) {
        to_read = (jint)sizeof(stack_buf);
    }

    ssize_t n;
    do {
        n = read((int)fd, stack_buf, (size_t)to_read);
    } while (n < 0 && errno == EINTR);

    if (n > 0) {
        (*env)->SetByteArrayRegion(env, jbuffer, offset, (jsize)n, stack_buf);
        return (jint)n;
    }
    if (n == 0 || (n < 0 && errno == EIO)) {
        return -1; // Normal EOF when PTY slave exits
    }
    if (errno == EAGAIN || errno == EWOULDBLOCK) {
        return 0;
    }
    return -1;
}

JNIEXPORT jint JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeWrite(
    JNIEnv* env,
    jclass clazz,
    jint fd,
    jbyteArray jbuffer,
    jint offset,
    jint length
) {
    (void)clazz;
    if (fd < 0 || jbuffer == NULL || offset < 0 || length < 0) {
        return -1;
    }
    if (length == 0) return 0;
    jsize buf_len = (*env)->GetArrayLength(env, jbuffer);
    if (offset >= buf_len || length > buf_len - offset) {
        return -1;
    }

    jbyte chunk[4096];
    jint total_written = 0;

    while (total_written < length) {
        jint want = length - total_written;
        if (want > (jint)sizeof(chunk)) {
            want = (jint)sizeof(chunk);
        }
        (*env)->GetByteArrayRegion(env, jbuffer, offset + total_written, want, chunk);
        if ((*env)->ExceptionCheck(env)) {
            return -1;
        }

        jint chunk_written = 0;
        while (chunk_written < want) {
            ssize_t w = write((int)fd, chunk + chunk_written, (size_t)(want - chunk_written));
            if (w > 0) {
                chunk_written += (jint)w;
            } else if (w < 0 && errno == EINTR) {
                continue;
            } else {
                return -1;
            }
        }
        total_written += chunk_written;
    }
    return total_written;
}

JNIEXPORT void JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeSetWindowSize(
    JNIEnv* env,
    jclass clazz,
    jint fd,
    jint rows,
    jint cols
) {
    (void)env;
    (void)clazz;
    if (fd < 0) return;
    struct winsize sz;
    memset(&sz, 0, sizeof(sz));
    sz.ws_row = (rows > 0 && rows <= 1000) ? (unsigned short)rows : 24;
    sz.ws_col = (cols > 0 && cols <= 1000) ? (unsigned short)cols : 80;
    ioctl((int)fd, TIOCSWINSZ, &sz);
}

JNIEXPORT void JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeSendSignal(
    JNIEnv* env,
    jclass clazz,
    jint pid,
    jint sig
) {
    (void)env;
    (void)clazz;
    if (pid <= 0 || sig <= 0) return;
    // Target foreground process group first, fall back to direct PID
    if (kill((pid_t)(-pid), (int)sig) != 0) {
        kill((pid_t)pid, (int)sig);
    }
}

JNIEXPORT jint JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeWaitFor(
    JNIEnv* env,
    jclass clazz,
    jint pid
) {
    (void)env;
    (void)clazz;
    if (pid <= 0) return -1;
    int status = 0;
    pid_t r;
    do {
        r = waitpid((pid_t)pid, &status, 0);
    } while (r < 0 && errno == EINTR);

    if (r < 0) return -1;
    if (WIFEXITED(status)) return (jint)WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return (jint)(-WTERMSIG(status));
    return 0;
}

JNIEXPORT void JNICALL
Java_dev_arcpane_files_terminal_NativePty_nativeClose(
    JNIEnv* env,
    jclass clazz,
    jint fd
) {
    (void)env;
    (void)clazz;
    if (fd >= 0) {
        close((int)fd);
    }
}
