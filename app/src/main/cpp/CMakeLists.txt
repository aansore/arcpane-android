cmake_minimum_required(VERSION 3.22.1)
project(arcpane_pty LANGUAGES C)

add_library(arcpane_pty SHARED arcpane_pty.c)

target_compile_options(arcpane_pty PRIVATE
    -std=c11
    -fPIC
    -Wall
    -Wextra
    -O2
)

# Android 15+ 16KB memory page size alignment compatibility
target_link_options(arcpane_pty PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
target_link_libraries(arcpane_pty ${log-lib})
