cmake_minimum_required(VERSION 3.22.1)
project("geostamp_native" LANGUAGES CXX)

add_library(geostamp_shield SHARED
    geostamp_shield.cpp
)

if(DEFINED EXPECTED_CERT_SHA256 AND NOT EXPECTED_CERT_SHA256 STREQUAL "")
    target_compile_definitions(geostamp_shield PRIVATE EXPECTED_CERT_SHA256="${EXPECTED_CERT_SHA256}")
else()
    target_compile_definitions(geostamp_shield PRIVATE EXPECTED_CERT_SHA256="")
endif()

add_library(geostamp_vision SHARED
    geostamp_vision.cpp
)

foreach(tgt geostamp_shield geostamp_vision)
    target_compile_options(${tgt} PRIVATE
        -O3
        -fvisibility=hidden
        -ffunction-sections
        -fdata-sections
        -fno-rtti
        -fno-exceptions
    )
    target_link_options(${tgt} PRIVATE
        -Wl,-z,max-page-size=16384
        -Wl,-z,common-page-size=16384
        -Wl,--gc-sections
        -Wl,--exclude-libs,ALL
        -s
    )
endforeach()

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(geostamp_shield ${log-lib})
target_link_libraries(geostamp_vision ${jnigraphics-lib} ${log-lib})
