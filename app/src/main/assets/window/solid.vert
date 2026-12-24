attribute vec3 place;
attribute vec3 outward;

uniform mat4 model;
uniform mat4 lens;
uniform mat3 turn;
uniform vec2 size;          // of the window

varying vec3 normal;
varying vec3 seen;
varying float up;
varying float wave;         // how much the water before it leans towards the light

#water

void main() {
    vec4 world = model * vec4(place, 1.0);
    // The rings lie on the glass, at the distance where one step in the room is one dp.
    vec3 bend = water(vec2(size.x * 0.5 + world.x * 1500.0 / -world.z, size.y * 0.5 - world.y * 1500.0 / -world.z));
    world.xy += vec2(-bend.x, bend.y);
    wave = bend.z;
    seen = world.xyz;
    up = place.y;
    normal = turn * outward;
    gl_Position = lens * world;
}
