cmake_minimum_required(VERSION 3.22.1)
project("geostamp_shield" LANGUAGES CXX)

add_library(geostamp_shield SHARED
    geostamp_shield.cpp
)

if(DEFINED EXPECTED_CERT_SHA256 AND NOT EXPECTED_CERT_SHA256 STREQUAL "")
    target_compile_definitions(geostamp_shield PRIVATE EXPECTED_CERT_SHA256="${EXPECTED_CERT_SHA256}")
else()
    target_compile_definitions(geostamp_shield PRIVATE EXPECTED_CERT_SHA256="")
endif()

target_compile_options(geostamp_shield PRIVATE
    -O2
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -fno-rtti
    -fno-exceptions
)

# Mandatory Android 15/16 16 KB page-size alignment + dead-code & symbol stripping
target_link_options(geostamp_shield PRIVATE
    -Wl,-z,max-page-size=16384
    -Wl,-z,common-page-size=16384
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -s
)

find_library(log-lib log)
target_link_libraries(geostamp_shield ${log-lib})
