// One star for every day. x and y are its place, z how near it is, w which day it belongs to.
attribute vec4 star;

uniform vec2 size;
uniform vec2 tilt;
uniform float pixels;
uniform float time;
uniform float days;
uniform float slide;

varying float bright;

#water

void main() {
    float near = 0.4 + star.z * 0.6;
    vec2 q = star.xy * size - tilt * 26.0 * near;
    q.x -= slide * 60.0 * near;
    q -= water(q).xy;
    gl_Position = vec4(q.x / size.x * 2.0 - 1.0, 1.0 - q.y / size.y * 2.0, 0.0, 1.0);
    float born = clamp(days - star.w, 0.0, 1.0);
    bright = born * (0.62 + 0.38 * sin(time * (0.5 + star.z) + star.z * 40.0)) * mix(0.6, 1.0, star.z);
    gl_PointSize = pixels * mix(6.5, 17.0, star.z * star.z) * (1.0 + 2.5 * (1.0 - born)) * step(0.001, born);
}
