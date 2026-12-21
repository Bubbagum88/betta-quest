#!/bin/sh
# Runs on a PC with cc, python3 and zlib: sh xr-home/test/run.sh
set -e
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
python3 -I "$here/make_fixture.py" "$tmp/scene.zip"
echo "not a zip" > "$tmp/bad.zip"
cc -Wall -Wextra -fsanitize=address,undefined -o "$tmp/scene_test" "$here/scene_test.c" "$here/../src/main/cpp/scene.c" -lz -lm
"$tmp/scene_test" "$tmp/scene.zip" "$tmp/bad.zip"
cc -Wall -Wextra -Werror -fsanitize=address,undefined -o "$tmp/wm_test" "$here/wm_test.c" "$here/../src/main/cpp/wm/wm_geom.c" "$here/../src/main/cpp/wm/wm_input.c" "$here/../src/main/cpp/wm/wm_layers.c" "$here/../src/main/cpp/wm/wm_desktop.c" "$here/../src/main/cpp/wm/wm_devices.c" -lm
"$tmp/wm_test"
cc -Wall -Wextra -Werror -fsanitize=address,undefined -o "$tmp/guardian_draw_test" "$here/guardian_draw_test.c" "$here/../src/main/cpp/guardian_draw.c" -lm
"$tmp/guardian_draw_test"
cc -Wall -Wextra -Werror -fsanitize=address,undefined -o "$tmp/anim_sample_test" "$here/anim_sample_test.c" "$here/../src/main/cpp/anim_sample.c" -lm
"$tmp/anim_sample_test"
