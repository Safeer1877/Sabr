// The rings of drops on the glass. Added to every shader that is bent by them. All in dp and seconds.
uniform vec4 drops[8];      // place, age, and weight: 0 for no drop

// How far the picture at q is shifted, and in z how much the surface there leans towards the light.
vec3 water(vec2 q) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        vec4 drop = drops[i];
        if (drop.w > 0.0) {
            vec2 away = q - drop.xy;
            float far = max(length(away), 0.001);
            float behind = drop.z * 250.0 - far;
            float body = behind / 58.0 - 0.9;
            float fade = exp(-drop.z * 1.0) * smoothstep(2.6, 1.9, drop.z) * smoothstep(0.0, 14.0, far);
            float height = drop.w * exp(-body * body) * fade;
            float phase = behind * 0.165;
            sum += vec3(away / far * sin(phase) * height * 11.0, cos(phase) * height * -away.y / far);
        }
    }
    return sum;
}
