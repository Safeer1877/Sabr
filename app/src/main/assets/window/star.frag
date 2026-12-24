precision mediump float;

varying float bright;

uniform vec3 colour;
uniform float strength;

void main() {
    float r = length(gl_PointCoord * 2.0 - 1.0);
    float a = exp(-r * r * 16.0) * 1.2 + 0.34 * exp(-r * r * 3.5) * (1.0 - smoothstep(0.6, 1.0, r));
    a = clamp(a, 0.0, 1.0) * bright * strength;
    gl_FragColor = vec4(colour * a, a);
}
