#version 150

// Halo lumineux : 0 extrait les zones tres claires, 1 et 2 flou gaussien separable, 3 recomposition.
uniform sampler2D DiffuseSampler;
uniform vec2 Texel;
uniform float Mode;
uniform float Threshold;
uniform float Strength;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    if (Mode < 0.5) {
        vec3 sum = vec3(0.0);
        for (int x = -1; x <= 1; x += 2)
            for (int y = -1; y <= 1; y += 2) {
                vec3 c = texture(DiffuseSampler, texCoord + vec2(x, y) * Texel).rgb;
                float bright = max(c.r, max(c.g, c.b));
                sum += c * smoothstep(Threshold, Threshold + 0.25, bright);
            }
        fragColor = vec4(sum * 0.25, 1.0);
    } else if (Mode < 2.5) {
        vec2 axis = Mode < 1.5 ? vec2(Texel.x, 0.0) : vec2(0.0, Texel.y);
        float weights[5] = float[](0.227, 0.194, 0.121, 0.054, 0.016);
        vec3 sum = texture(DiffuseSampler, texCoord).rgb * weights[0];
        for (int i = 1; i < 5; i++) {
            sum += texture(DiffuseSampler, texCoord + axis * float(i) * 2.0).rgb * weights[i];
            sum += texture(DiffuseSampler, texCoord - axis * float(i) * 2.0).rgb * weights[i];
        }
        fragColor = vec4(sum, 1.0);
    } else {
        fragColor = vec4(texture(DiffuseSampler, texCoord).rgb * Strength, 1.0);
    }
}
