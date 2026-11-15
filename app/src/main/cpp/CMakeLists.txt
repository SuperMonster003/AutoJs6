cmake_minimum_required(VERSION 3.22)
project(autojs6_file_ops LANGUAGES C)
add_library(autojs6_file_ops SHARED privileged_file_ops.c)
target_compile_options(autojs6_file_ops PRIVATE -Wall -Wextra -Werror)
target_link_options(autojs6_file_ops PRIVATE
    -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

add_library(autojs6_pty SHARED pty_termios.c)
target_compile_options(autojs6_pty PRIVATE -Wall -Wextra -Werror)
target_link_options(autojs6_pty PRIVATE
    -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

add_library(autojs6_image_copy SHARED image_plane_copy.c)
target_compile_options(autojs6_image_copy PRIVATE -Wall -Wextra -Werror -O2)
target_link_libraries(autojs6_image_copy PRIVATE jnigraphics)
target_link_options(autojs6_image_copy PRIVATE
    -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)
