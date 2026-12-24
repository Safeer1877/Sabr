// The air inside the window: slow currents of colour, the light behind the number, the floor it hangs
// over, the dawn at the horizon and the light held in the edge of the glass. Distances are in dp.
precision highp float;

uniform vec2 size;          // of the window
uniform float pixels;       // of this picture, for one dp
uniform float time;
uniform float power;        // 0: the light is out, 1: it is on
uniform float glow;         // how strongly it shines
uniform float dark;         // 1 for a dark theme
uniform float corner;       // radius of the phone's own corners
uniform vec2 lamp;          // where the light hangs
uniform vec2 tilt;          // how the phone leans
uniform vec4 floorPool;     // centre, width and height of the pool of light under the number
uniform vec3 dawn;          // place on the horizon, and strength
uniform float lift;         // 1 while the number floats, 0 when it rests
uniform vec3 skyTop, skyMiddle, skyBottom, cloudOne, cloudTwo, light, rimOne, rimTwo, ground;

#water

float noise(vec2 q) {
    return fract(sin(dot(q, vec2(12.9898, 78.233))) * 43758.5453);
}

// Light adds to a dark room, and washes over a bright one.
vec3 shine(vec3 base, vec3 colour, float amount) {
    float a = clamp(amount, 0.0, 1.0);
    return mix(mix(base, colour, a), 1.0 - (1.0 - base) * (1.0 - colour * a), dark);
}

vec3 air(vec2 u, vec2 v) {
    float drift = 0.07 * sin(u.x * 2.6 + time * 0.13) + 0.05 * sin(u.x * 4.3 - time * 0.09 + u.y * 3.0);
    float y = clamp(u.y * 1.12 + drift, 0.0, 1.0);
    vec3 k = mix(skyTop, skyMiddle, smoothstep(0.0, 0.6, y));
    k = mix(k, skyBottom, smoothstep(0.5, 1.08, y));
    vec2 one = v - vec2(0.2 + 0.22 * sin(time * 0.071), 0.42 + 0.3 * sin(time * 0.053 + 1.0));
    vec2 two = v - vec2(0.85 + 0.2 * cos(time * 0.061), 1.35 + 0.28 * sin(time * 0.047 + 2.0));
    k = mix(k, cloudOne, 0.62 * exp(-dot(one, one) * 3.4));
    return mix(k, cloudTwo, 0.5 * exp(-dot(two, two) * 2.9));
}

vec3 underneath(vec3 k, vec2 q) {
    vec2 f = (q - floorPool.xy) / floorPool.zw;
    vec2 wide = f * vec2(0.78, 0.3);
    k = shine(k, light, 0.4 * exp(-dot(wide, wide) * 3.6) * power * min(glow, 1.2));
    vec2 tight = f * mix(1.02, 1.3, lift);
    float shadow = exp(-pow(dot(tight, tight), mix(1.5, 0.9, lift)) * mix(2.2, 1.7, lift));
    float strength = smoothstep(1.0, 40.0, floorPool.z) * shadow * mix(0.8, mix(0.6, 0.78, dark), lift);
    return mix(k, mix(skyMiddle * 0.72, skyTop * 0.45, dark), strength);
}

// Light held in the edge of the glass, deeper on the side the phone leans away from.
vec3 frame(vec3 k, vec2 q) {
    vec2 middle = size * 0.5;
    vec2 m = abs(q - middle) - middle + corner;
    float inside = corner - length(max(m, 0.0)) - min(max(m.x, m.y), 0.0);
    float depth = max(inside, 0.0);
    vec2 wall = exp(-(middle - abs(q - middle)) / 26.0) * sign(q - middle);
    float lean = clamp(1.0 + 1.1 * dot(wall, tilt), 0.55, 1.8);
    float turn = atan(q.y - middle.y, (q.x - middle.x) * size.y / size.x);
    vec3 rim = mix(rimOne, rimTwo, smoothstep(0.12, 0.88, 0.5 + 0.5 * sin(turn + time * 0.19)));
    float along = 0.72 + 0.28 * sin(turn * 2.0 - time * 0.23);
    float d = depth / lean;
    float edge = 0.85 * exp(-d / 5.0) + 0.5 * exp(-d / 19.0) + mix(0.36, 0.2, dark) * exp(-d / 60.0);
    float held = clamp(edge * along * mix(0.4, 1.0, power), 0.0, 1.0);
    k = mix(mix(k, rim, held), 1.0 - (1.0 - k) * (1.0 - rim * held), dark * 0.75);
    k = mix(k, mix(vec3(1.0), light, 0.5), 0.75 * exp(-depth * depth / 3.0) * mix(0.25, 1.0, power) * along);
    return mix(k, ground, 1.0 - smoothstep(-0.9, 0.6, inside));
}

void main() {
    vec2 at = vec2(gl_FragCoord.x / pixels, size.y - gl_FragCoord.y / pixels);
    vec3 wave = water(at);
    vec2 q = at + wave.xy;
    vec2 u = q / size;
    vec3 k = air(u, vec2(u.x, u.y * size.y / size.x));

    float far = length((q - lamp - tilt * 14.0) / size.x * vec2(1.0, 1.06));
    float halo = 0.95 * exp(-far * far * 13.0) + 0.5 * exp(-far * 3.9);
    k = shine(k, light, (1.0 - exp(-1.75 * halo)) * power * glow);
    k *= mix(mix(0.93, 0.6, dark), 1.0, mix(0.25, 1.0, power));

    k = underneath(k, q);
    vec2 n = (q - dawn.xy) / size.x;
    vec2 near = n * vec2(1.0, 1.75);
    k = shine(k, light, dawn.z * (0.9 * exp(-dot(near, near) * 30.0) + 0.3 * exp(-abs(n.y) * 16.0) * exp(-n.x * n.x * 5.0)));
    k = shine(k, mix(vec3(1.0), light, 0.55), max(wave.z, 0.0) * 0.42);
    k *= 1.0 - clamp(-wave.z, 0.0, 1.0) * mix(0.2, 0.32, dark);
    k = frame(k, at + wave.xy * 0.5);
    gl_FragColor = vec4(k + (noise(gl_FragCoord.xy + fract(time)) - 0.5) / 160.0, 1.0);
}
