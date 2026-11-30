#version 150

// Image d'impact : les corps proches du coup deviennent des silhouettes noires sur un fond uni, traverse de
// traits de vitesse qui partent du point d'impact. La position de chaque pixel est reconstruite depuis la
// profondeur, comme pour l'etalonnage des ultimes.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform sampler2D TerrainSampler; // profondeur du decor seul, avant les entites

uniform mat4 ProjInv;
uniform mat4 ViewInv;
uniform vec3 Center;    // point d'impact, relatif a la camera
uniform float Floor;    // sol sous les combattants, relatif a la camera
uniform float Radius;   // rayon autour du coup ou les corps deviennent des silhouettes
uniform vec2 Focus;     // point d'impact a l'ecran
uniform vec3 Paper;     // couleur du fond
uniform float Strength; // 0 : image normale, 1 : image d'impact pleine
uniform float Aspect;

in vec2 texCoord;
out vec4 fragColor;

float hash(float n) { return fract(sin(n) * 43758.5453); }

void main() {
    vec3 scene = texture(DiffuseSampler, texCoord).rgb;
    float depth = texture(DepthSampler, texCoord).r;
    vec4 clip = vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = ProjInv * clip;
    view /= view.w;
    vec3 world = (ViewInv * vec4(view.xyz, 0.0)).xyz;
    bool sky = depth >= 0.99999;

    // Silhouette : ce qui passe devant le decor (corps, armes, effets) pres du coup. Le decor reste du cote
    // du fond, sol et murs compris.
    float terrain = texture(TerrainSampler, texCoord).r;
    vec3 offset = world - Center;
    float near = length(offset.xz);
    bool body = !sky && depth < terrain - 0.00001 && near < Radius && world.y > Floor - 0.5
            && world.y < Center.y + 3.0;

    // Traits de vitesse rayonnant depuis le point d'impact, plus denses loin du centre.
    vec2 d = (texCoord - Focus) * vec2(Aspect, 1.0);
    float angle = atan(d.y, d.x);
    float ray = floor((angle + 3.14159) / 6.28318 * 96.0);
    float lit = step(0.62, hash(ray)) * smoothstep(0.18, 0.75, length(d));
    vec3 paper = mix(Paper, Paper * 0.55, lit);

    vec3 ink = vec3(0.015);
    vec3 frame = body ? ink : paper;
    fragColor = vec4(mix(scene, frame, Strength), 1.0);
}
