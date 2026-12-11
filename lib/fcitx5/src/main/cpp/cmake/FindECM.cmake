# Locate Extra CMake Modules without assuming a fixed installation prefix.
# Supports Termux, Linux, macOS and other CMake package search locations.

if(WIN32)
    message(FATAL_ERROR
        "Fcitx5 Android Termux build is not supported on Windows. "
        "Build this project in Termux or a Linux environment."
    )
endif()

set(_ECM_HINTS)
if(DEFINED ENV{ECM_DIR} AND NOT "$ENV{ECM_DIR}" STREQUAL "")
    list(APPEND _ECM_HINTS "$ENV{ECM_DIR}")
endif()
if(DEFINED ENV{PREFIX} AND NOT "$ENV{PREFIX}" STREQUAL "")
    list(APPEND _ECM_HINTS
        "$ENV{PREFIX}/share/ECM/cmake"
        "$ENV{PREFIX}/lib/cmake/ECM"
    )
endif()

find_package(ECM REQUIRED CONFIG
    HINTS ${_ECM_HINTS}
    PATH_SUFFIXES share/ECM/cmake lib/cmake/ECM
)

unset(_ECM_HINTS)
