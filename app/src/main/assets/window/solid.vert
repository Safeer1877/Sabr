attribute vec3 place;
attribute vec3 outward;

uniform mat4 model;
uniform mat4 lens;
uniform mat3 turn;

varying vec3 normal;
varying vec3 seen;
varying float up;

void main() {
    vec4 world = model * vec4(place, 1.0);
    seen = world.xyz;
    up = place.y;
    normal = turn * outward;
    gl_Position = lens * world;
}
