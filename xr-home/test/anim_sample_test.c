/* Host tests for anim_sample.c. Expected values worked by hand from the
 * glTF 2.0 spec's interpolation formulas, not from the code. */
#include "../src/main/cpp/anim_sample.h"

#include <math.h>
#include <stdio.h>

static int fails;
#define CHECK(c) do { if (!(c)) { printf("FAIL %s:%d %s\n", __FILE__, __LINE__, #c); fails++; } } while (0)
#define NEAR(a, b, e) CHECK(fabsf((float)(a) - (float)(b)) <= (e))

int main(void) {
    CHECK(anim_interp_from_name("STEP") == ANIM_STEP);
    CHECK(anim_interp_from_name("step") == ANIM_STEP);
    CHECK(anim_interp_from_name("CubicSpline") == ANIM_CUBIC);
    CHECK(anim_interp_from_name("LINEAR") == ANIM_LINEAR);
    CHECK(anim_interp_from_name("CATMULLROMSPLINE") == ANIM_LINEAR);
    CHECK(anim_interp_from_name(NULL) == ANIM_LINEAR);

    const float times[3] = {1, 2, 4};
    NEAR(anim_loop_time(times, 3, 1), 1, 0);
    NEAR(anim_loop_time(times, 3, 5), 2, 1e-6f);    /* 1 + (4 mod 3) */
    NEAR(anim_loop_time(times, 3, 0.5f), 3.5f, 1e-6f);   /* before start wraps to the end side */
    NEAR(anim_loop_time(times, 1, 9), 1, 0);

    /* LINEAR vec3: key 0 (0,0,0) at 1, key 1 (2,4,6) at 2: at 1.5 -> (1,2,3). */
    const float pos[9] = {0, 0, 0, 2, 4, 6, 2, 4, 6};
    float o[4];
    CHECK(anim_sample(times, pos, 3, 3, false, ANIM_LINEAR, 1.5f, o));
    NEAR(o[0], 1, 1e-6f); NEAR(o[1], 2, 1e-6f); NEAR(o[2], 3, 1e-6f);
    anim_sample(times, pos, 3, 3, false, ANIM_LINEAR, 3, o);   /* held between equal keys */
    NEAR(o[0], 2, 1e-6f);
    anim_sample(times, pos, 3, 3, false, ANIM_LINEAR, 0, o);   /* before first key */
    NEAR(o[2], 0, 0);
    anim_sample(times, pos, 3, 3, false, ANIM_LINEAR, 9, o);   /* after last */
    NEAR(o[2], 6, 0);

    /* STEP holds the earlier key until the next time. */
    anim_sample(times, pos, 3, 3, false, ANIM_STEP, 1.99f, o);
    NEAR(o[0], 0, 0);
    anim_sample(times, pos, 3, 3, false, ANIM_STEP, 2.0f, o);
    NEAR(o[0], 2, 0);

    /* Rotation: identity to 90 degrees about Z, halfway is 45 degrees: (0,0,sin22.5,cos22.5). */
    const float rt[2] = {0, 1};
    const float q[8] = {0, 0, 0, 1, 0, 0, 0.70710678f, 0.70710678f};
    anim_sample(rt, q, 2, 4, true, ANIM_LINEAR, 0.5f, o);
    NEAR(o[2], 0.38268343f, 1e-5f); NEAR(o[3], 0.92387953f, 1e-5f);
    /* Shortest path: the same end rotation negated gives the same midpoint. */
    const float qn[8] = {0, 0, 0, 1, 0, 0, -0.70710678f, -0.70710678f};
    anim_sample(rt, qn, 2, 4, true, ANIM_LINEAR, 0.5f, o);
    NEAR(o[2], 0.38268343f, 1e-5f); NEAR(o[3], 0.92387953f, 1e-5f);

    /* CUBICSPLINE scalar, keys at 0 and 1: values 0 and 1, tangents all 0.
     * Hermite with zero tangents at u = 0.5: h00 = h01 = 0.5 -> 0.5; at u = 0.25 smoothstep 0.15625. */
    const float ct[2] = {0, 1};
    const float cv[6] = {0, 0, 0, 0, 1, 0};   /* in, value, out per key */
    anim_sample(ct, cv, 2, 1, false, ANIM_CUBIC, 0.5f, o);
    NEAR(o[0], 0.5f, 1e-6f);
    anim_sample(ct, cv, 2, 1, false, ANIM_CUBIC, 0.25f, o);
    NEAR(o[0], 0.15625f, 1e-6f);
    /* Out-tangent 1 on key 0 over dt 1 at u = 0.5: h10 = 0.125 - 0.5 + 0.5 = 0.125 -> 0.5 + 0.125 = 0.625. */
    const float cv2[6] = {0, 0, 1, 0, 1, 0};
    anim_sample(ct, cv2, 2, 1, false, ANIM_CUBIC, 0.5f, o);
    NEAR(o[0], 0.625f, 1e-6f);
    /* Before the first key a cubic track gives the key's value, not its tangent. */
    anim_sample(ct, cv2, 2, 1, false, ANIM_CUBIC, -1, o);
    NEAR(o[0], 0, 0);

    CHECK(!anim_sample(times, pos, 0, 3, false, ANIM_LINEAR, 1, o));
    CHECK(!anim_sample(times, pos, 3, 5, false, ANIM_LINEAR, 1, o));
    printf(fails ? "anim_sample: %d FAILED\n" : "anim_sample: all passed\n", fails);
    return fails != 0;
}
