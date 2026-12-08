#version 150

// Etalonnage de la Gravite du Roi demon (docs/gameplay/LUCIFERO.md, section 4), d'apres l'episode 10 de la
// saison 2 de l'anime et les chapitres 318-319 du manga :
// - Ciel de crepuscule : nuages lourds bordeaux presque noirs en haut, bande magenta brulante a l'horizon, brume
//   violet bleu sous l'horizon. Ni lune ni disque derriere Lucifero, ni ecran teinte d'une seule couleur.
// - Le relief garde ses couleurs, tirees vers le violet dans les ombres et le rose dans les lumieres.
// - Traits de pression sombres qui tombent pendant l'ecrasement (Streaks), comme les lignes noires de l'anime.
// - La singularite eclaire le relief d'une lueur violette et courbe la lumiere autour d'elle (Lens).
// - Ondes annulaires projetees sur le sol (WaveA : pression puis tension, WaveB : onde de choc de l'impact).
// - Les marches du cratere en terrasses rougeoient apres l'impact (Crater, CraterGlow).

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;

uniform mat4 ProjInv;
uniform mat4 ViewInv;
uniform mat4 ViewProj;
uniform float Time;
uniform float Grade;
uniform float Night;
uniform float Dark;
uniform float Streaks;
uniform vec3 Flash;
uniform vec4 Sphere;
uniform float SphereLight;
uniform float Lens;
uniform vec3 Target;
uniform vec3 WaveA;
uniform vec3 WaveB;
uniform vec4 Crater;
uniform float CraterGlow;
uniform float CraterDepth;

in vec2 texCoord;
out vec4 fragColor;

const vec3 SHADOW = vec3(0.05, 0.035, 0.12);
const vec3 MID = vec3(0.50, 0.25, 0.42);
const vec3 HIGH = vec3(1.0, 0.82, 0.84);
const vec3 HAZE = vec3(0.62, 0.26, 0.46);
const vec3 VIOLET = vec3(0.62, 0.24, 1.0);

vec3 tone(float l) {
    return l < 0.5 ? mix(SHADOW, MID, l * 2.0) : mix(MID, HIGH, (l - 0.5) * 2.0);
}

// Position relative a la camera du pixel uv, a la profondeur donnee.
vec3 world(vec2 uv, float depth) {
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = ProjInv * clip;
    view /= view.w;
    return (ViewInv * vec4(view.xyz, 0.0)).xyz;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.03;
        a *= 0.5;
    }
    return v;
}

vec3 sky(vec3 dir) {
    float up = clamp(dir.y, -0.4, 1.0);
    // Degrade du crepuscule : brume violet bleu sous l'horizon, liseré orange rose, bande magenta, cramoisi, zenith
    // bordeaux presque noir.
    vec3 color = mix(vec3(0.24, 0.17, 0.40), vec3(0.10, 0.07, 0.20), smoothstep(0.0, -0.35, up));
    color = mix(color, vec3(1.0, 0.56, 0.46), smoothstep(-0.04, 0.0, up));
    color = mix(color, vec3(0.98, 0.32, 0.52), smoothstep(0.0, 0.07, up));
    color = mix(color, vec3(0.55, 0.10, 0.28), smoothstep(0.07, 0.32, up));
    color = mix(color, vec3(0.10, 0.025, 0.09), smoothstep(0.32, 0.85, up));
    // Nuages lourds : bandes sombres etirees, plus denses vers le haut, dessous rosis pres de l'horizon.
    vec2 flow = dir.xz / max(0.06, dir.y + 0.12);
    float clouds = fbm(flow * vec2(0.7, 2.4) + vec2(Time * 0.004, 0.0));
    float cover = smoothstep(0.62 - 0.22 * Night - 0.25 * smoothstep(0.05, 0.6, up), 0.85, clouds) * smoothstep(0.0, 0.05, up);
    vec3 cloud = mix(vec3(0.18, 0.04, 0.10), vec3(0.07, 0.015, 0.06), smoothstep(0.1, 0.7, up));
    cloud += vec3(1.0, 0.36, 0.48) * (1.0 - smoothstep(0.0, 0.3, up)) * smoothstep(0.55, 0.8, clouds) * 0.45;
    color = mix(color, cloud, cover * 0.92);
    // Apres l'impact, le ciel s'eclaircit vers l'orange rose du bilan (Night retombe).
    color *= mix(1.15, 0.8, Night);
    return color;
}

/** Traits de pression : lignes fines et sombres qui tombent, au hasard des colonnes de l'ecran. */
float streaks(vec2 uv) {
    float columns = 260.0;
    float column = floor(uv.x * columns);
    float seed = hash(vec2(column, 7.13));
    if (seed < 0.83) return 0.0;
    float across = abs(fract(uv.x * columns) - 0.5);
    float thin = 1.0 - smoothstep(0.08, 0.22 + 0.12 * fract(seed * 13.0), across);
    float speed = 1.6 + 2.4 * fract(seed * 31.0);
    float run = fract(uv.y * (0.7 + fract(seed * 7.0)) + Time * speed * 0.05 + seed * 9.0);
    float span = 0.25 + 0.45 * fract(seed * 57.0);
    return thin * smoothstep(0.0, 0.04, run) * (1.0 - smoothstep(span - 0.1, span, run));
}

void main() {
    vec2 uv = texCoord;
    float depth0 = texture(DepthSampler, uv).r;
    vec3 ray = normalize(world(uv, depth0));
    float dist0 = length(world(uv, depth0));
    vec3 photon = vec3(0.0);

    // Lentille gravitationnelle : autour de la singularite, on lit l'image la ou la lumiere a ete deviee.
    if (Lens > 0.001 && Sphere.w > 0.05) {
        float dc = length(Sphere.xyz);
        vec3 c = Sphere.xyz / dc;
        float theta = acos(clamp(dot(ray, c), -1.0, 1.0));
        float thetaR = asin(min(0.999, Sphere.w / dc));
        float thetaE = thetaR * 1.5;
        float reach = thetaR * 5.0;
        if (theta > thetaR && theta < reach && dist0 > dc - Sphere.w) {
            float bent = theta - thetaE * thetaE / theta;
            vec3 u = normalize(ray - c * dot(ray, c) + vec3(1e-5));
            vec3 dir = c * cos(bent) + u * sin(bent);
            vec4 clip = ViewProj * vec4(dir * 64.0, 1.0);
            if (clip.w > 0.0) {
                vec2 bentUv = clamp(clip.xy / clip.w * 0.5 + 0.5, 0.001, 0.999);
                float fade = smoothstep(reach, thetaR * 2.0, theta) * Lens;
                uv = mix(uv, bentUv, fade);
            }
            // Anneau de photons, fin et violet, juste au bord de la silhouette.
            photon = VIOLET * exp(-pow((theta - thetaR * 1.08) / (thetaR * 0.05), 2.0)) * 0.9 * Lens;
        }
    }

    vec3 scene = texture(DiffuseSampler, uv).rgb;
    float depth = texture(DepthSampler, uv).r;
    vec3 pos = world(uv, depth);
    vec3 dir = normalize(pos);
    bool isSky = depth >= 0.99999;
    float lum = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    float l = smoothstep(0.03, 0.92, lum);
    vec3 graded;

    if (isSky) {
        graded = sky(dir);
    } else {
        // Les teintes de la scene restent lisibles : la tonalite violette et rose se melange a la couleur d'origine.
        graded = mix(tone(l), scene * vec3(1.0, 0.70, 0.92), 0.38) * (1.0 - 0.35 * Night);
        float haze = 1.0 - exp(-length(pos) / 140.0);
        graded = mix(graded, mix(vec3(0.95, 0.48, 0.52), HAZE, Night), haze * 0.6);
        // Lueur violette de la singularite sur le relief.
        if (Sphere.w > 0.05) {
            vec3 toSphere = pos - Sphere.xyz;
            float d2 = dot(toSphere, toSphere);
            float r2 = Sphere.w * Sphere.w;
            graded += VIOLET * SphereLight * (r2 * 3.0 / (d2 + r2)) * (0.25 + 0.75 * l);
        }
        vec3 normal = normalize(cross(dFdx(pos), dFdy(pos)));
        float facingUp = smoothstep(0.55, 0.85, abs(normal.y));
        vec3 rel = pos - Target;
        float h = length(rel.xz);
        float vertical = 1.0 - smoothstep(CraterDepth + 8.0, CraterDepth + 20.0, abs(rel.y));
        // Ondes au sol.
        float a = WaveA.z * exp(-pow((h - WaveA.x) / max(0.5, WaveA.y), 2.0));
        float b = WaveB.z * exp(-pow((h - WaveB.x) / max(0.5, WaveB.y), 2.0));
        graded += (VIOLET * a * 0.8 + vec3(1.0, 0.75, 1.0) * b * 1.2) * facingUp * vertical;
        // Marches du cratere : traits violets brulants sur chaque terrasse.
        if (CraterGlow > 0.001) {
            float ang = atan(rel.z, rel.x);
            float rim = Crater.x * (1.0 + 0.035 * sin(7.0 * ang + Crater.y) + 0.025 * sin(13.0 * ang + Crater.z)
                    + 0.015 * sin(23.0 * ang + Crater.w));
            float e = h / max(0.5, rim);
            float lines = 0.0;
            for (int k = 0; k < 5; k++) {
                float edge = 1.0 - float(k) * 0.18;
                float pulse = 0.7 + 0.3 * sin(Time * 0.25 + float(k) * 1.7);
                lines += exp(-pow((e - edge) * rim / 1.1, 2.0)) * pulse;
            }
            float inside = 1.0 - smoothstep(1.0, 1.06, e);
            float floorGlow = (1.0 - smoothstep(0.0, 0.3, e)) * 0.35;
            graded += vec3(0.9, 0.2, 0.7) * (lines * 0.7 + floorGlow) * inside * vertical * CraterGlow;
        }
    }
    graded *= 1.0 - Dark * 0.5;
    graded *= 1.0 - Streaks * 0.7 * streaks(texCoord);
    vec3 color = mix(scene, graded, Grade);
    color += photon * Grade;
    color += Flash;
    vec2 v = texCoord - 0.5;
    color *= 1.0 - Grade * 0.45 * dot(v, v) * 1.8;
    fragColor = vec4(color, 1.0);
}
