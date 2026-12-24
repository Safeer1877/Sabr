attribute vec2 spot;

void main() {
    gl_Position = vec4(spot, 0.0, 1.0);
}
