#version 150

// Etalonnage des Fleches du jugement : ciel nocturne, terrain eclaire par la lumiere du sceau,
// glyphe projete sur le relief, onde de choc et fissures du cratere. Le relief est reconstruit
// depuis la profondeur : les decalcomanies epousent le terrain reel.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform sampler2D GlyphSampler;
uniform sampler2D CrackSampler;

uniform mat4 ProjInv;
uniform mat4 ViewInv;
uniform vec3 Center;      // centre au sol, relatif a la camera
uniform float Radius;
uniform float Ceiling;    // hauteur du sceau au-dessus du centre
uniform float Dark;
uniform float Amber;
uniform float Desat;
uniform vec3 Flash;
uniform float GlyphAlpha;
uniform float GlyphTurn;
uniform float Ring;
uniform float RingAlpha;
uniform float Crack;
uniform float Seal;
uniform float Time;
uniform float Style;      // forme de Patry : 0 base, 1 elfe noir (lumiere noire), 2 protecteur d'Elysia
uniform mat4 LightPos;    // colonnes : xyz relatif a la camera, w rayon
uniform mat4 LightColor;  // colonnes : rgb, a intensite

in vec2 texCoord;
out vec4 fragColor;

// Choisis selon Style au debut de main.
vec3 GOLD;
vec3 WHITE_GOLD;
float DIM;

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

vec3 skyColor(vec3 dir) {
    float up = clamp(dir.y, -0.2, 1.0);
    if (Style > 0.5 && Style < 1.5) {
        // Elfe noir : ciel d'or cendre, brule vers le zenith, strie de trainees plus pales. Ni nuit, ni rouge.
        float angle = atan(dir.z, dir.x);
        float veil = sin(angle * 5.0 + up * 9.0) * sin(angle * 11.0 - up * 5.0);
        vec3 ash = mix(vec3(0.66, 0.55, 0.36), vec3(0.30, 0.24, 0.16), smoothstep(0.0, 0.95, up));
        return ash * (1.0 + 0.10 * veil);
    }
    vec3 night = mix(vec3(0.050, 0.026, 0.012), vec3(0.008, 0.006, 0.014), smoothstep(0.0, 0.8, up));
    // Protecteur : une aube verte plutot que la nuit.
    if (Style > 1.5) night = mix(vec3(0.200, 0.235, 0.120), vec3(0.045, 0.085, 0.070), smoothstep(0.0, 0.8, up));
    // Etoiles discretes.
    vec2 cell = floor(vec2(atan(dir.z, dir.x) * 180.0, up * 260.0));
    float star = step(0.9965, hash(cell)) * smoothstep(0.05, 0.4, up);
    night += vec3(star) * 0.8 * (0.6 + 0.4 * sin(Time * 0.3 + hash(cell) * 40.0));
    return night;
}

void main() {
    GOLD = Style > 1.5 ? vec3(0.74, 0.90, 0.40) : vec3(1.0, 0.70, 0.26);
    WHITE_GOLD = Style > 1.5 ? vec3(0.88, 1.0, 0.76) : vec3(1.0, 0.92, 0.70);
    // Part du terrain eteinte : une lumiere noire se lit sur un monde encore clair.
    DIM = Style > 1.5 ? 0.62 : Style > 0.5 ? 0.50 : 0.86;
    vec3 scene = texture(DiffuseSampler, texCoord).rgb;
    float depth = texture(DepthSampler, texCoord).r;
    vec4 clip = vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = ProjInv * clip;
    view /= view.w;
    vec3 world = (ViewInv * vec4(view.xyz, 0.0)).xyz;
    vec3 dir = normalize(world);
    bool sky = depth >= 0.99999;

    vec3 color = scene;
    // Avant l'ascension : le ciel et le terrain virent a l'ambre.
    color = mix(color, color * vec3(1.18, 0.86, 0.55) + vec3(0.06, 0.025, 0.0), Amber);

    vec3 rel = world - Center;
    float horizontal = length(rel.xz);
    if (sky) {
        vec3 night = skyColor(dir);
        // Halo du sceau dans le ciel.
        vec3 sealDir = normalize(Center + vec3(0.0, Ceiling, 0.0));
        float toward = max(dot(dir, sealDir), 0.0);
        // Lueur douce : le sceau et ses pointes portent la lumiere, pas un soleil au zenith.
        night += GOLD * (pow(toward, 90.0) * 0.30 + pow(toward, 10.0) * 0.08) * Seal;
        color = mix(color, night, Dark);
    } else {
        vec3 lit = vec3(1.0 - DIM * Dark);
        for (int i = 0; i < 4; i++) {
            vec4 light = LightPos[i];
            vec4 tint = LightColor[i];
            if (tint.a <= 0.0) continue;
            float d = length(world - light.xyz) / light.w;
            lit += tint.rgb * tint.a * clamp(1.0 - d * d, 0.0, 1.0) / (1.0 + 6.0 * d * d);
        }
        color *= lit;
        float fog = smoothstep(80.0, 220.0, length(world)) * Dark;
        color = mix(color, skyColor(dir) * 1.2 + GOLD * 0.02, fog);

        // Normale reconstruite depuis le relief : les decalcomanies ne couvrent que les surfaces tournees vers le ciel.
        vec3 normal = normalize(cross(dFdx(world), dFdy(world)));
        float floorFacing = smoothstep(0.55, 0.85, abs(normal.y));
        float slack = (1.0 - smoothstep(4.0, 9.0, abs(rel.y))) * floorFacing;
        if (GlyphAlpha > 0.0 && horizontal < Radius) {
            float c = cos(GlyphTurn), s = sin(GlyphTurn);
            vec2 uv = mat2(c, -s, s, c) * rel.xz / Radius * 0.5 + 0.5;
            float glyph = texture(GlyphSampler, uv).a;
            float pulse = 0.75 + 0.25 * sin(Time * 0.35 - horizontal * 0.25);
            if (Style > 0.5 && Style < 1.5) {
                // Glyphe d'encre, borde d'une lueur : le texte sombre boit la lumiere du sol.
                color += GOLD * smoothstep(0.02, 0.5, glyph) * GlyphAlpha * slack * 0.35;
                color = mix(color, vec3(0.04, 0.032, 0.024), smoothstep(0.35, 0.8, glyph) * GlyphAlpha * slack * 0.92);
            } else {
                color += GOLD * glyph * GlyphAlpha * slack * pulse * 1.6;
            }
            color += GOLD * 0.06 * GlyphAlpha * slack * (1.0 - horizontal / Radius);
        }
        if (RingAlpha > 0.0) {
            float band = exp(-pow((horizontal - Ring) / 1.6, 2.0));
            color += WHITE_GOLD * band * RingAlpha * (1.0 - smoothstep(6.0, 16.0, abs(rel.y))) * (0.35 + 0.65 * floorFacing) * 2.2;
        }
        if (Crack > 0.0 && horizontal < 15.0) {
            float veins = texture(CrackSampler, rel.xz / 30.0 + 0.5).a;
            float heat = Crack * (1.0 - horizontal / 15.0);
            color += (vec3(1.0, 0.55, 0.16) * veins * heat * 2.4 * floorFacing + vec3(1.0, 0.6, 0.2) * heat * 0.12)
                     * (1.0 - smoothstep(6.0, 12.0, abs(rel.y + 4.0)));
        }
    }

    float grey = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(grey) * vec3(1.05, 1.0, 0.92), Desat);
    color += Flash;
    // Vignette, plus forte quand le ciel s'eteint.
    vec2 v = texCoord - 0.5;
    color *= 1.0 - dot(v, v) * (0.35 + 0.9 * Dark * (DIM / 0.86));
    fragColor = vec4(color, 1.0);
}
