// The window on iPhone. It is the Android app's window (app/src/main/assets/window), written for Metal:
// the same light, the same air, the same solids. Lengths are in points, and y runs down from the top.
#include <metal_stdlib>
using namespace metal;

// Every value has four places, so that Swift and Metal can never disagree about where one begins.
struct SkyInput {
    float4 size;          // width, height, pixels of this picture for one point, corner radius of the phone
    float4 moment;        // time, power, glow, 1 for a dark theme
    float4 lamp;          // where the light hangs, how the phone leans
    float4 floorPool;     // centre, width and height of the pool of light under the number
    float4 dawn;          // place on the horizon, strength, and 1 while the number floats
    float4 skyTop, skyMiddle, skyBottom, cloudOne, cloudTwo, light, rimOne, rimTwo, ground;
    float4 drops[8];      // place, age, and weight: 0 for no drop
};

struct StarInput {
    float4 size;          // width, height, pixels for one point, time
    float4 moment;        // how the phone leans, days, slide
    float4 colour;        // and strength
    float4 drops[8];
};

struct RoomInput {
    float4x4 lens;
    float4 light, rimOne, rimTwo, skyTop;
    float4 lamp;          // place, power
    float4 moment;        // 1 for a dark theme, width and height of the window
    float4 drops[8];
};

struct SolidInput {
    float4x4 model;
    float4 colour;        // and alpha
    float4 deep;          // and how strongly it is lit
    float4 shape;         // height, material, 1 / scale
};

// The rings of one drop.
static float3 rings(float4 drop, float2 q) {
    float2 away = q - drop.xy;
    float far = max(length(away), 0.001);
    float behind = drop.z * 250.0 - far;
    float body = behind / 58.0 - 0.9;
    float fade = exp(-drop.z) * (1.0 - smoothstep(1.9, 2.6, drop.z)) * smoothstep(0.0, 14.0, far);
    float height = drop.w * exp(-body * body) * fade;
    float phase = behind * 0.165;
    return float3(away / far * sin(phase) * height * 11.0, cos(phase) * height * -away.y / far);
}

// All drops on the glass: how far the picture at q is shifted, and in z how much the surface
// there leans towards the light.
static float3 water(constant float4 *drops, float2 q) {
    float3 sum = float3(0.0);
    for (int i = 0; i < 8; i++) {
        if (drops[i].w > 0.0) { sum += rings(drops[i], q); }
    }
    return sum;
}

// The words and buttons in front of the window, bent by the same rings.
[[ stitchable ]] float2 underWater(
    float2 place, float2 corner, device const float *numbers, int count
) {
    float2 sum = float2(0.0);
    for (int i = 0; i + 3 < count; i += 4) {
        float4 drop = float4(numbers[i], numbers[i + 1], numbers[i + 2], numbers[i + 3]);
        if (drop.w > 0.0) { sum += rings(drop, place + corner).xy; }
    }
    return place + sum;
}

static float noise(float2 q) {
    return fract(sin(dot(q, float2(12.9898, 78.233))) * 43758.5453);
}

vertex float4 fullCorner(uint index [[vertex_id]]) {
    return float4(index == 1 ? 3.0 : -1.0, index == 2 ? 3.0 : -1.0, 0.0, 1.0);
}

// Light adds to a dark room, and washes over a bright one.
static float3 shine(float3 base, float3 colour, float amount, float dark) {
    float a = saturate(amount);
    return mix(mix(base, colour, a), 1.0 - (1.0 - base) * (1.0 - colour * a), dark);
}

static float3 air(constant SkyInput &in, float2 u, float2 v) {
    float time = in.moment.x;
    float drift = 0.07 * sin(u.x * 2.6 + time * 0.13) + 0.05 * sin(u.x * 4.3 - time * 0.09 + u.y * 3.0);
    float y = saturate(u.y * 1.12 + drift);
    float3 k = mix(in.skyTop.rgb, in.skyMiddle.rgb, smoothstep(0.0, 0.6, y));
    k = mix(k, in.skyBottom.rgb, smoothstep(0.5, 1.08, y));
    float2 one = v - float2(0.2 + 0.22 * sin(time * 0.071), 0.42 + 0.3 * sin(time * 0.053 + 1.0));
    float2 two = v - float2(0.85 + 0.2 * cos(time * 0.061), 1.35 + 0.28 * sin(time * 0.047 + 2.0));
    k = mix(k, in.cloudOne.rgb, 0.62 * exp(-dot(one, one) * 3.4));
    return mix(k, in.cloudTwo.rgb, 0.5 * exp(-dot(two, two) * 2.9));
}

static float3 underneath(constant SkyInput &in, float3 k, float2 q) {
    float power = in.moment.y, glow = in.moment.z, dark = in.moment.w, lift = in.dawn.w;
    float2 f = (q - in.floorPool.xy) / in.floorPool.zw;
    float2 wide = f * float2(0.78, 0.3);
    k = shine(k, in.light.rgb, 0.4 * exp(-dot(wide, wide) * 3.6) * power * min(glow, 1.2), dark);
    float2 tight = f * mix(1.02, 1.3, lift);
    float shadow = exp(-pow(dot(tight, tight), mix(1.5, 0.9, lift)) * mix(2.2, 1.7, lift));
    float strength = smoothstep(1.0, 40.0, in.floorPool.z) * shadow * mix(0.8, mix(0.6, 0.78, dark), lift);
    return mix(k, mix(in.skyMiddle.rgb * 0.72, in.skyTop.rgb * 0.45, dark), strength);
}

// Light held in the edge of the glass, deeper on the side the phone leans away from.
static float3 frame(constant SkyInput &in, float3 k, float2 q) {
    float time = in.moment.x, power = in.moment.y, dark = in.moment.w, corner = in.size.w;
    float2 size = in.size.xy;
    float2 middle = size * 0.5;
    float2 m = abs(q - middle) - middle + corner;
    float inside = corner - length(max(m, 0.0)) - min(max(m.x, m.y), 0.0);
    float depth = max(inside, 0.0);
    float2 wall = exp(-(middle - abs(q - middle)) / 26.0) * sign(q - middle);
    float lean = clamp(1.0 + 1.1 * dot(wall, in.lamp.zw), 0.55, 1.8);
    float turn = atan2(q.y - middle.y, (q.x - middle.x) * size.y / size.x);
    float3 rim = mix(in.rimOne.rgb, in.rimTwo.rgb, smoothstep(0.12, 0.88, 0.5 + 0.5 * sin(turn + time * 0.19)));
    float along = 0.72 + 0.28 * sin(turn * 2.0 - time * 0.23);
    float d = depth / lean;
    float edge = 0.85 * exp(-d / 5.0) + 0.5 * exp(-d / 19.0) + mix(0.36, 0.2, dark) * exp(-d / 60.0);
    float held = saturate(edge * along * mix(0.4, 1.0, power));
    k = mix(mix(k, rim, held), 1.0 - (1.0 - k) * (1.0 - rim * held), dark * 0.75);
    k = mix(k, mix(float3(1.0), in.light.rgb, 0.5), 0.75 * exp(-depth * depth / 3.0) * mix(0.25, 1.0, power) * along);
    return mix(k, in.ground.rgb, 1.0 - smoothstep(-0.9, 0.6, inside));
}

fragment float4 skyColour(float4 place [[position]], constant SkyInput &in [[buffer(0)]]) {
    float power = in.moment.y, glow = in.moment.z, dark = in.moment.w;
    float2 size = in.size.xy;
    float2 at = place.xy / in.size.z;
    float3 wave = water(in.drops, at);
    float2 q = at + wave.xy;
    float2 u = q / size;
    float3 k = air(in, u, float2(u.x, u.y * size.y / size.x));

    float far = length((q - in.lamp.xy - in.lamp.zw * 14.0) / size.x * float2(1.0, 1.06));
    float halo = 0.95 * exp(-far * far * 13.0) + 0.5 * exp(-far * 3.9);
    k = shine(k, in.light.rgb, (1.0 - exp(-1.75 * halo)) * power * glow, dark);
    k *= mix(mix(0.93, 0.6, dark), 1.0, mix(0.25, 1.0, power));

    k = underneath(in, k, q);
    float2 n = (q - in.dawn.xy) / size.x;
    float2 near = n * float2(1.0, 1.75);
    float morning = 0.9 * exp(-dot(near, near) * 30.0) + 0.3 * exp(-abs(n.y) * 16.0) * exp(-n.x * n.x * 5.0);
    k = shine(k, in.light.rgb, in.dawn.z * morning, dark);
    k = shine(k, mix(float3(1.0), in.light.rgb, 0.55), max(wave.z, 0.0) * 0.42, dark);
    k *= 1.0 - saturate(-wave.z) * mix(0.2, 0.32, dark);
    k = frame(in, k, at + wave.xy * 0.5);
    return float4(k + (noise(place.xy + fract(in.moment.x)) - 0.5) / 160.0, 1.0);
}

// Lays the small picture of the air over the whole window. The grain hides the steps between colours.
fragment float4 pasteColour(
    float4 place [[position]], constant float4 &target [[buffer(0)]], texture2d<float> picture [[texture(0)]]
) {
    constexpr sampler soft(filter::linear, address::clamp_to_edge);
    float3 k = picture.sample(soft, place.xy / target.xy).rgb;
    return float4(k + (noise(place.xy) - 0.5) / 160.0, 1.0);
}

struct StarSpot {
    float4 place [[position]];
    float size [[point_size]];
    float bright;
};

// One star for every day. x and y are its place, z how near it is, w which day it belongs to.
vertex StarSpot starCorner(
    uint index [[vertex_id]], constant float4 *stars [[buffer(0)]], constant StarInput &in [[buffer(1)]]
) {
    float4 star = stars[index];
    float near = 0.4 + star.z * 0.6;
    float2 q = star.xy * in.size.xy - in.moment.xy * 26.0 * near;
    q.x -= in.moment.w * 60.0 * near;
    q -= water(in.drops, q).xy;
    float born = saturate(in.moment.z - star.w);
    StarSpot out;
    out.place = float4(q.x / in.size.x * 2.0 - 1.0, 1.0 - q.y / in.size.y * 2.0, 0.0, 1.0);
    out.bright = born * (0.62 + 0.38 * sin(in.size.w * (0.5 + star.z) + star.z * 40.0)) * mix(0.6, 1.0, star.z);
    out.size = max(1.0, in.size.z * mix(6.5, 17.0, star.z * star.z) * (1.0 + 2.5 * (1.0 - born)));
    return out;
}

fragment float4 starColour(
    StarSpot spot [[stage_in]], float2 point [[point_coord]], constant StarInput &in [[buffer(1)]]
) {
    float r = length(point * 2.0 - 1.0);
    float a = exp(-r * r * 16.0) * 1.2 + 0.34 * exp(-r * r * 3.5) * (1.0 - smoothstep(0.6, 1.0, r));
    a = saturate(a) * spot.bright * in.colour.w;
    return float4(in.colour.rgb * a, a);
}

struct SolidSpot {
    float4 place [[position]];
    float3 normal;
    float3 seen;          // the eye is at the origin
    float up;
    float wave;           // how much the water before it leans towards the light
};

vertex SolidSpot solidCorner(
    uint index [[vertex_id]], constant packed_float3 *corners [[buffer(0)]],
    constant RoomInput &room [[buffer(1)]], constant SolidInput &solid [[buffer(2)]]
) {
    float3 place = corners[index * 2], outward = corners[index * 2 + 1];
    float4 world = solid.model * float4(place, 1.0);
    // The rings lie on the glass, at the distance where one step in the room is one point.
    float2 glass = room.moment.yz * 0.5 + float2(world.x, -world.y) * 1500.0 / -world.z;
    float3 bend = water(room.drops, glass);
    world.xy += float2(-bend.x, bend.y);
    SolidSpot out;
    out.place = room.lens * world;
    out.seen = world.xyz;
    out.normal = (solid.model * float4(outward, 0.0)).xyz * solid.shape.z;
    out.up = place.y;
    out.wave = bend.z;
    return out;
}

// The room the surface mirrors: a soft box overhead, a coloured rim on each side, the light behind.
static float3 mirrored(constant RoomInput &room, float3 deep, float3 r) {
    float dark = room.moment.x;
    float3 k = mix(deep * 0.55, mix(room.skyTop.rgb, float3(1.0), mix(0.72, 0.3, dark)), smoothstep(-0.7, 0.85, r.y));
    float box = smoothstep(0.62, 0.7, r.y) * (1.0 - smoothstep(0.5, 0.62, abs(r.x + 0.12))) * smoothstep(-0.4, 0.1, r.z + 0.5);
    k += box * 0.95;
    k += room.rimOne.rgb * 0.75 * smoothstep(0.55, 0.98, -r.x) + room.rimTwo.rgb * 0.75 * smoothstep(0.55, 0.98, r.x);
    return k + room.light.rgb * 1.3 * (1.0 - smoothstep(-0.9, 0.15, r.z));
}

// What floats in the window: porcelain, pearl or ember, lit from above, from both rims and from behind.
fragment float4 solidColour(
    SolidSpot spot [[stage_in]], constant RoomInput &room [[buffer(1)]], constant SolidInput &solid [[buffer(2)]]
) {
    float3 colour = solid.colour.rgb, deep = solid.deep.rgb, light = room.light.rgb;
    float alpha = solid.colour.w, lit = solid.deep.w, material = solid.shape.y;
    float power = room.lamp.w, dark = room.moment.x;
    float3 n = normalize(spot.normal + float3(0.0, spot.wave * 0.9, 0.0));
    float3 v = normalize(-spot.seen);
    float facing = saturate(dot(n, v));
    float3 r = reflect(-v, n);
    float y = saturate(spot.up / solid.shape.x);
    float3 body = mix(deep, colour, smoothstep(0.0, 0.85, (0.5 + 0.5 * n.y) * 0.62 + y * 0.42));
    body *= 0.62 + 0.5 * max(dot(n, normalize(float3(-0.35, 0.75, 0.6))), 0.0);
    float glance = pow(1.0 - facing, 3.0);
    float spark = max(dot(r, normalize(float3(-0.3, 0.82, 0.5))), 0.0);
    float3 mirror = mirrored(room, deep, r);
    float3 k;
    if (material < 0.5) {
        k = mix(body * 1.08, mirror, 0.05 + 0.5 * glance) + pow(spark, 40.0) * 0.6;
    } else if (material < 1.5) {
        float3 sheen = 0.5 + 0.5 * cos(6.283 * (facing * 0.9 + y * 0.35 + float3(0.0, 0.33, 0.67)));
        k = mix(body, sheen, 0.34) * mix(1.0, 1.08, dark);
        k = mix(k, mirror, 0.2 + 0.6 * glance) + pow(spark, 70.0) * 0.8;
    } else {
        float core = (1.0 - smoothstep(0.2, 0.95, facing)) + 0.55 * (1.0 - y);
        k = mix(deep * 0.5, mix(colour, light, 0.45), saturate(core * 0.9) * mix(0.2, 1.0, power));
        k = mix(k, mirror, 0.12 + 0.55 * glance);
    }
    // The light behind wraps round every edge.
    float wrap = pow(1.0 - facing, 1.7) * (0.45 + 0.55 * max(dot(n, normalize(room.lamp.xyz - spot.seen)), 0.0));
    k += light * wrap * mix(0.55, 1.1, dark) * power * lit;
    float3 unlit = mix(float3(dot(k, float3(0.3, 0.59, 0.11))), deep, 0.3) * 0.72;
    k = mix(unlit, k, mix(0.35, 1.0, power) * lit + (1.0 - lit) * 0.35);
    k = saturate(k + mix(float3(1.0), light, 0.4) * spot.wave * 0.28);
    return float4(k * alpha, alpha);
}
