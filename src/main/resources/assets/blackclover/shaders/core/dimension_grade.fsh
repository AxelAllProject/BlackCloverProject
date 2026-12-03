#version 150

// Etalonnage de la Taillade dimensionnelle : le monde vire au rouge comme dans l'episode de reference.
// Ombres pourpres presque noires, tons moyens rouges, hautes lumieres rose pale ; ciel rouge brumeux, plus
// clair a l'horizon ; brume rouge avec la distance. Bleach : flash monochrome, presque blanc, de la frappe.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;

uniform mat4 ProjInv;
uniform mat4 ViewInv;
uniform float Red;
uniform float Dark;
uniform float Bleach;
uniform vec3 Flash;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

const vec3 SHADOW = vec3(0.075, 0.006, 0.014);
const vec3 MID = vec3(0.64, 0.15, 0.13);
const vec3 HIGH = vec3(1.0, 0.82, 0.77);
const vec3 HAZE = vec3(0.70, 0.25, 0.21);

vec3 tone(float l) {
    return l < 0.5 ? mix(SHADOW, MID, l * 2.0) : mix(MID, HIGH, (l - 0.5) * 2.0);
}

void main() {
    vec3 scene = texture(DiffuseSampler, texCoord).rgb;
    float depth = texture(DepthSampler, texCoord).r;
    vec4 clip = vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = ProjInv * clip;
    view /= view.w;
    vec3 world = (ViewInv * vec4(view.xyz, 0.0)).xyz;
    vec3 dir = normalize(world);
    bool sky = depth >= 0.99999;

    float lum = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    // Contraste marque : le rouge mange les tons moyens, les ombres tombent au noir.
    float l = smoothstep(0.03, 0.92, lum);
    vec3 graded = tone(l);
    if (sky) {
        float up = clamp(dir.y, -0.15, 1.0);
        graded = mix(vec3(0.82, 0.36, 0.30), vec3(0.28, 0.035, 0.045), smoothstep(-0.05, 0.85, up));
        // Voiles de brume lents.
        float veil = sin(dir.x * 6.0 + Time * 0.01) * sin(dir.z * 5.0 - Time * 0.013) * 0.5 + 0.5;
        graded *= 0.9 + 0.12 * veil * (1.0 - up);
    } else {
        float haze = 1.0 - exp(-length(view.xyz) / 85.0);
        graded = mix(graded, HAZE, haze * 0.6);
    }
    graded *= 1.0 - Dark * 0.45;
    vec3 color = mix(scene, graded, Red);

    // Flash de la frappe : image monochrome, voilee de blanc, les ombres restent lisibles.
    vec3 bleached = vec3(0.32 + 0.72 * l);
    color = mix(color, bleached, Bleach);
    color += Flash;

    vec2 v = texCoord - 0.5;
    color *= 1.0 - Red * 0.6 * dot(v, v) * 1.7;
    fragColor = vec4(color, 1.0);
}
