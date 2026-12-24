// Lays the small picture of the air over the whole window. The grain hides the steps between colours.
precision highp float;

uniform sampler2D picture;
uniform vec2 target;

float noise(vec2 q) {
    return fract(sin(dot(q, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec3 k = texture2D(picture, gl_FragCoord.xy / target).rgb;
    gl_FragColor = vec4(k + (noise(gl_FragCoord.xy) - 0.5) / 160.0, 1.0);
}
