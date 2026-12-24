// What floats in the window: porcelain, pearl or ember, lit from above, from both rims and from behind.
precision highp float;

varying vec3 normal;
varying vec3 seen;          // the eye is at the origin
varying float up;
varying float wave;

uniform vec3 colour, deep, light, rimOne, rimTwo, skyTop;
uniform vec3 lamp;
uniform float power;
uniform float alpha;
uniform float material;     // 0 porcelain, 1 pearl, 2 ember
uniform float dark;
uniform float height;       // of the shape, so that colour can run from its foot to its top
uniform float lit;          // 0 for a part that is switched off

// The room the surface mirrors: a soft box overhead, a coloured rim on each side, the light behind.
vec3 room(vec3 r) {
    vec3 k = mix(deep * 0.55, mix(skyTop, vec3(1.0), mix(0.72, 0.3, dark)), smoothstep(-0.7, 0.85, r.y));
    float box = smoothstep(0.62, 0.7, r.y) * (1.0 - smoothstep(0.5, 0.62, abs(r.x + 0.12))) * smoothstep(-0.4, 0.1, r.z + 0.5);
    k += vec3(box) * 0.95;
    k += rimOne * 0.75 * smoothstep(0.55, 0.98, -r.x) + rimTwo * 0.75 * smoothstep(0.55, 0.98, r.x);
    return k + light * 1.3 * (1.0 - smoothstep(-0.9, 0.15, r.z));
}

void main() {
    vec3 n = normalize(normal + vec3(0.0, wave * 0.9, 0.0));
    vec3 v = normalize(-seen);
    float facing = clamp(dot(n, v), 0.0, 1.0);
    vec3 r = reflect(-v, n);
    float y = clamp(up / height, 0.0, 1.0);
    vec3 body = mix(deep, colour, smoothstep(0.0, 0.85, (0.5 + 0.5 * n.y) * 0.62 + y * 0.42));
    body *= 0.62 + 0.5 * max(dot(n, normalize(vec3(-0.35, 0.75, 0.6))), 0.0);
    float glance = pow(1.0 - facing, 3.0);
    float spark = max(dot(r, normalize(vec3(-0.3, 0.82, 0.5))), 0.0);
    vec3 mirror = room(r);
    vec3 k;
    if (material < 0.5) {
        k = mix(body * 1.08, mirror, 0.05 + 0.5 * glance) + pow(spark, 40.0) * 0.6;
    } else if (material < 1.5) {
        vec3 sheen = 0.5 + 0.5 * cos(6.283 * (facing * 0.9 + y * 0.35 + vec3(0.0, 0.33, 0.67)));
        k = mix(body, sheen, 0.34) * mix(1.0, 1.08, dark);
        k = mix(k, mirror, 0.2 + 0.6 * glance) + pow(spark, 70.0) * 0.8;
    } else {
        float core = (1.0 - smoothstep(0.2, 0.95, facing)) + 0.55 * (1.0 - y);
        k = mix(deep * 0.5, mix(colour, light, 0.45), clamp(core * 0.9, 0.0, 1.0) * mix(0.2, 1.0, power));
        k = mix(k, mirror, 0.12 + 0.55 * glance);
    }
    // The light behind wraps round every edge.
    float wrap = pow(1.0 - facing, 1.7) * (0.45 + 0.55 * max(dot(n, normalize(lamp - seen)), 0.0));
    k += light * wrap * mix(0.55, 1.1, dark) * power * lit;
    vec3 unlit = mix(vec3(dot(k, vec3(0.3, 0.59, 0.11))), deep, 0.3) * 0.72;
    k = mix(unlit, k, mix(0.35, 1.0, power) * lit + (1.0 - lit) * 0.35);
    k = clamp(k + mix(vec3(1.0), light, 0.4) * wave * 0.28, 0.0, 1.0);
    gl_FragColor = vec4(k * alpha, alpha);
}
