#version 150
// Plasma surface and pink/turquoise blast adapted from the original supernova shader.
// Scene color -> separate Veil post target -> resolve; sky pixels only, no sky replacement.
uniform sampler2D DiffuseSampler0;
uniform sampler2D DiffuseDepthSampler;
uniform mat4 InverseProjection,InverseView;
uniform vec3 StarDirection;
uniform float Time,Charge,BlastAge,EventFade,AngularRadius,Shake,StarScreenX,StarScreenY,FlashScale;
in vec2 texCoord;
out vec4 fragColor;
float novaHash3(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float novaNoise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(novaHash3(i + vec3(0.0, 0.0, 0.0)), novaHash3(i + vec3(1.0, 0.0, 0.0)), f.x),
            mix(novaHash3(i + vec3(0.0, 1.0, 0.0)), novaHash3(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
        mix(mix(novaHash3(i + vec3(0.0, 0.0, 1.0)), novaHash3(i + vec3(1.0, 0.0, 1.0)), f.x),
            mix(novaHash3(i + vec3(0.0, 1.0, 1.0)), novaHash3(i + vec3(1.0, 1.0, 1.0)), f.x), f.y),
        f.z);
}

float novaFbm5(vec3 p) {
    float a = 0.5;
    float s = 0.0;
    for (int i = 0; i < 5; i++) {
        s += a * novaNoise3(p);
        p = p * 2.02 + vec3(13.1, 7.7, 3.3);
        a *= 0.5;
    }
    return s;
}

float novaFbm3(vec3 p) {
    float a = 0.5;
    float s = 0.0;
    for (int i = 0; i < 3; i++) {
        s += a * novaNoise3(p);
        p = p * 2.02 + vec3(13.1, 7.7, 3.3);
        a *= 0.5;
    }
    return s;
}

float h13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 novaHash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

// Cost-bounded animated Worley approximation: 8 neighbours instead of 27.
// Preserves the rounded gas cells and palette used by the original shader.
float novaCellular(vec3 p) {
    vec3 cell = floor(p);
    vec3 f = fract(p);
    float md = 4.0;
    for (int x = 0; x <= 1; x++) {
        for (int y = 0; y <= 1; y++) {
            for (int z = 0; z <= 1; z++) {
                vec3 g = vec3(float(x), float(y), float(z));
                vec3 rnd = novaHash33(cell + g);
                vec3 point = 0.5 + 0.48 * sin(Time * 0.35 + 6.2831853 * rnd);
                vec3 delta = g + point - f;
                md = min(md, dot(delta, delta));
            }
        }
    }
    return sqrt(md);
}

float ridge(float v){return 1.0-abs(2.0*v-1.0);}
vec4 starSurface(vec3 n,float mu){
    // la de siempre, pero hecha de gas: el color se arrastra en remolinos suaves (doble deformación), sin celdas ni bordes duros
    float spd = 0.10 + 0.6 * Charge;
    vec3 q = n * 3.0 + vec3(0.0, Time * spd * 0.15, Time * spd * 0.1);
    float w = novaFbm3(q * 0.9 - Time * 0.02);
    float w2 = novaFbm3(q * 1.3 + w * 2.0 + vec3(5.0, Time * 0.03, 2.0));
    vec3 qd = q + (vec3(w, w2, novaFbm3(q * 0.8 + 9.0)) - 0.5) * 2.2;      // gas retorcido
    float f = novaFbm5(qd);                                  // manchas grandes y blandas
    float gr = novaFbm5(qd * 2.6 + Time * 0.04);             // grano fino de nube
    float vein = pow(ridge(novaFbm5(qd * 1.5 + 4.0)), 5.0);

    // el color sube con la cuenta atrás: naranja ardiente -> dorado -> amarillo pálido -> blanco cálido
    float calor = smoothstep(0.0, 0.50, Charge);
    vec3 dark = mix(vec3(0.60, 0.12, 0.03), vec3(0.88, 0.34, 0.07), calor);
    vec3 orange = mix(vec3(1.0, 0.42, 0.08), vec3(1.0, 0.66, 0.20), calor);
    vec3 yellow = mix(vec3(1.0, 0.78, 0.38), vec3(1.0, 0.92, 0.62), calor);
    vec3 col = mix(dark, orange, smoothstep(0.26, 0.60, f));
    col = mix(col, yellow, smoothstep(0.50, 0.78, f * 0.6 + gr * 0.5));
    col *= 0.82 + 0.38 * gr;
    float gran = 1.0 - smoothstep(0.10, 0.70, novaCellular(qd * 1.7));            // granulación de plasma: celdas brillantes con bordes más oscuros
    float gran2 = 1.0 - smoothstep(0.15, 0.75, novaCellular(qd * 4.3 + 3.0));      // celdas más finas encima
    col *= 0.70 + 0.55 * gran * (1.0 - 0.5 * Charge) + 0.18 * gran2;
    float mancha = smoothstep(0.60, 0.74, novaFbm3(q * 0.8 + 3.0));              // manchas solares oscuras
    col *= 1.0 - 0.50 * mancha * (1.0 - Charge);
    col += vec3(1.0, 0.80, 0.45) * pow(gran, 3.0) * 0.30 * (1.0 - Charge);    // centros de celda muy brillantes
    col = mix(col, vec3(0.50, 0.09, 0.03), vein * 0.45);                 // vetas oscuras, más suaves
    // volumen de gas: lados claros y oscuros de cada nube
    float ee = 0.12;
    float gx = novaFbm3(qd * 2.0 + vec3(ee, 0.0, 0.0)) - novaFbm3(qd * 2.0 - vec3(ee, 0.0, 0.0));
    float gy = novaFbm3(qd * 2.0 + vec3(0.0, ee, 0.0)) - novaFbm3(qd * 2.0 - vec3(0.0, ee, 0.0));
    col *= 0.82 + 0.40 * clamp(0.5 - (gx * 0.6 + gy * 0.8) * 2.6, 0.0, 1.0);
    col *= 0.55 + 0.6 * pow(mu, 0.6);                                   // oscurecimiento al borde
    col += vec3(1.0, 0.55, 0.2) * pow(1.0 - mu, 3.0) * 0.6;             // borde encendido

    float wh = smoothstep(0.35, 0.95, Charge);
    vec3 hot = mix(vec3(1.0, 0.93, 0.80), vec3(1.0, 0.99, 0.95), pow(mu, 2.0)) * (1.2 + 0.4 * gr);
    col = mix(col, hot, wh);
    col *= 1.0 + (0.04 + 0.25 * Charge) * sin(Time * (5.0 + 40.0 * Charge));

    float edge = smoothstep(0.0, 0.16, mu + (f - 0.5) * 0.10);          // borde blando, de gas
    float fadeDisc = 1.0 - 0.9 * smoothstep(0.5, 0.95, Charge);   // al final se disuelve en el brillo, sin disco blanco
    return vec4(col, clamp(edge * fadeDisc, 0.0, 1.0));
}
vec4 blastSurface(vec3 n,float r,vec2 cs){
 float T=BlastAge;
        // rayas radiales (efecto de zoom, salen del centro)
        float s1 = novaFbm3(vec3(cs * 9.0, r * 1.4 - T * 0.35));
        float s2 = novaNoise3(vec3(cs * 28.0, r * 2.5 - T * 0.6));
        float streak = s1 * 0.65 + s2 * 0.45;

        // vetas moteadas rosa / turquesa, arrastradas hacia fuera
        vec3 q = n * 5.0 + vec3(cs * r * 2.2, -T * 0.08);
        float w = novaFbm3(q * 0.7 + T * 0.03);
        float m1 = novaFbm5(q + w * 1.7);
        float m2 = novaFbm5(q * 1.8 + w * 2.2 + 7.0);
        float vein = pow(ridge(m1), 5.0);
        float vein2 = pow(ridge(m2), 7.0);
        float which = smoothstep(0.42, 0.58, novaFbm3(n * 2.5 + 3.0));

        vec3 base = mix(vec3(1.0, 0.98, 1.0), vec3(0.86, 0.84, 0.90), smoothstep(0.0, 0.55, r));
        base *= 0.60 + 0.62 * streak;
        base = mix(base, vec3(1.0, 0.62, 0.78), smoothstep(0.55, 0.85, s2) * 0.30 * r);
        vec3 pinkV = vec3(1.0, 0.38, 0.60);
        vec3 tealV = vec3(0.45, 1.0, 0.92);
        vec3 col = base;
        col = mix(col, mix(pinkV, tealV, which), clamp(vein * 1.3 * smoothstep(0.05, 0.4, r), 0.0, 1.0) * 0.55);
        col = mix(col, mix(tealV, pinkV, which), clamp(vein2 * 1.5 * smoothstep(0.1, 0.5, r), 0.0, 1.0) * 0.45);

        // anillos de color hacia el borde con aberración cromática: turquesa dentro, rosa-rojo fuera
        float edgeN = (novaFbm3(vec3(cs * 5.0, T * 0.15)) - 0.5) * 0.08;
        float rr = r + edgeN;
        float tealRing = smoothstep(0.78, 0.90, rr) * (1.0 - smoothstep(0.91, 0.945, rr));
        col = mix(col, vec3(0.55, 1.0, 0.93) * (0.85 + 0.3 * streak), tealRing * 0.6);
        float pinkRim = smoothstep(0.945, 0.975, rr);
        col = mix(col, vec3(1.0, 0.25, 0.45) * (0.9 + 0.35 * streak), pinkRim);

        // ---- textura de gas: nubes que se hinchan, remolinos y huecos con volumen (los colores siguen siendo los de arriba)
        vec3 qg = n * 3.4 + vec3(cs * r * 1.7, -T * 0.09);
        float w1 = novaFbm5(qg * 0.7 + vec3(0.0, T * 0.02, 0.0));
        vec3 qw = qg + (vec3(w1, novaFbm3(qg * 0.7 + 5.0), novaFbm3(qg * 0.7 + 9.0)) - 0.5) * 2.6;
        float dens = novaFbm5(qw * 1.6);
        float bolsa = 1.0 - smoothstep(0.10, 0.70, novaCellular(qw * 2.3));          // bolsas redondas, como coliflor
        float nube = clamp(mix(dens, bolsa, 0.30) * 1.25 - 0.08, 0.0, 1.0);
        // sombreado falso: la luz viene de arriba-izquierda, así cada bulto tiene su lado claro y su lado oscuro
        float ee = 0.10;
        vec3 qh = qw * 1.6;
        float gx = novaFbm3(qh + vec3(ee, 0.0, 0.0)) - novaFbm3(qh - vec3(ee, 0.0, 0.0));
        float gy = novaFbm3(qh + vec3(0.0, ee, 0.0)) - novaFbm3(qh - vec3(0.0, ee, 0.0));
        float luzG = clamp(0.5 - (gx * 0.6 + gy * 0.8) * 3.2, 0.0, 1.0);
        col *= 0.80 + 0.40 * luzG;
        col = mix(col, col * vec3(0.74, 0.70, 0.92), (1.0 - smoothstep(0.20, 0.55, nube)) * 0.30);      // huecos más fríos
        col = mix(col, col + vec3(0.18, 0.16, 0.20), smoothstep(0.62, 0.95, nube) * 0.5);       // crestas más claras
        col = mix(vec3(dot(col, vec3(0.333))), col, 1.25);                                          // que no pierda color
        // hilos finos de gas que se estiran hacia fuera
        float hilo = pow(ridge(novaFbm3(vec3(cs * 6.0, r * 2.0 - T * 0.25) + qw * 0.4)), 5.0);
        col = mix(col, mix(vec3(0.62, 0.95, 1.0), vec3(1.0, 0.55, 0.75), which), hilo * 0.28 * smoothstep(0.1, 0.5, r));

        // núcleo blanco ardiente
        col += vec3(1.0, 0.98, 1.0) * (exp(-r * 9.0) * 1.1 + exp(-r * 3.0) * 0.15);
        // Only the tiny central ignition is near-white. The plasma shell retains its color.
        float ignition = exp(-max(BlastAge, 0.0) * 2.6);
        col += vec3(1.0, 0.88, 0.77) * ignition * exp(-r * 11.0) * 0.8;

        float alpha = (1.0 - smoothstep(0.985, 1.0, rr)) * mix(0.93, 0.80, smoothstep(0.3, 0.9, r));
        alpha *= 1.0 - 0.45 * smoothstep(0.55, 0.97, r) * (1.0 - nube);        // el borde se deshilacha un poco
        return vec4(col, clamp(alpha, 0.0, 1.0));
}
// Six camera-facing volume slices add depth without fullscreen ray marching.
// Scene geometry still occludes this distant celestial layer.
vec4 novaGasVolume(vec2 planar, float seconds) {
    float rr = dot(planar, planar);
    if (rr >= 1.0) return vec4(0.0);
    float extent = sqrt(max(0.0, 1.0 - rr));
    float dt = (2.0 * extent) / 6.0;
    float transmittance = 1.0;
    vec3 radiance = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        float z = -extent + (float(i) + 0.5) * dt;
        vec3 p = vec3(planar * 2.8, z * 2.8);
        float gas = novaNoise3(p + vec3(0.0, seconds * 0.14, -seconds * 0.10));
        float ridges = 1.0 - abs(2.0 * gas - 1.0);
        float density = smoothstep(0.25, 0.78, gas) * (0.55 + 0.45 * ridges);
        float extinction = 1.0 - exp(-density * dt * 1.32);
        float colorNoise = novaNoise3(p * 0.58 + vec3(4.0, seconds * 0.035, 2.0));
        vec3 gasColor = mix(vec3(0.96, 0.28, 0.56), vec3(0.24, 0.96, 0.91), colorNoise);
        radiance += transmittance * extinction * gasColor;
        transmittance *= 1.0 - extinction;
    }
    return vec4(radiance, 1.0 - transmittance);
}

// Camera-facing flare, morphing plasma and expanding sky shock fronts. The light
// falling on blocks is rendered independently by NovaLighting's Veil directional light.
void main(){
    vec2 jitter = vec2(sin(Time * 57.0) + 0.5 * sin(Time * 91.0), cos(Time * 63.0)) * Shake * 0.0016;
    vec2 uv = clamp(texCoord + jitter, vec2(0.001), vec2(0.999));
    vec4 scene = texture(DiffuseSampler0, uv);
    float depth = texture(DiffuseDepthSampler, uv).r;
    vec4 clip = InverseProjection * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 ray = normalize((InverseView * vec4(normalize(clip.xyz / clip.w), 0.0)).xyz);
    vec3 D = normalize(StarDirection);
    float theta = acos(clamp(dot(ray, D), -1.0, 1.0));
    bool blast = BlastAge >= 0.0;

    // Scale is only the envelope. Independent angular turbulence tears and twists
    // the outward-moving front instead of drawing a uniformly scaled sphere.
    float collapse = mix(1.0, 0.14, pow(Charge, 2.4));
    float growth = 1.0 - exp(-max(BlastAge, 0.0) / 6.4);
    float maxRadius = min(1.20, AngularRadius * 6.2);
    float radius = blast ? mix(AngularRadius * 0.14, maxRadius, growth) : AngularRadius * collapse;
    if (!blast) radius *= 1.0 + (0.022 + Charge * 0.046) * sin(Time * (2.1 + Charge * 26.0));

    vec3 up = abs(D.y) > 0.98 ? vec3(0.0, 0.0, 1.0) : vec3(0.0, 1.0, 0.0);
    vec3 right = normalize(cross(D, up));
    up = normalize(cross(right, D));
    vec2 q = vec2(dot(ray, right), dot(ray, up)) / max(sin(radius), 0.001);
    float r = length(q);
    float angle = atan(q.y, q.x);
    vec3 effect = vec3(0.0);
    float alpha = 0.0;

    if (depth > 0.99995 && dot(ray, D) > 0.0) {
        float warp = 0.0;
        if (blast && r < 1.70) {
            float eddy = novaNoise3(vec3(q * 2.7, BlastAge * 0.14));
            float rays = pow(max(0.0, sin(angle * 13.0 - BlastAge * 1.65)), 8.0);
            float shear = sin(angle * 7.0 + BlastAge * 0.68) * sin(angle * 4.0 - BlastAge * 1.10);
            warp = (eddy - 0.48) * 0.31 + rays * 0.13 + shear * 0.055;
        }
        float distortedR = r / max(0.64, 1.0 + warp);
        if (distortedR < 1.0) {
            float mu = sqrt(max(0.0, 1.0 - distortedR * distortedR));
            vec3 n = normalize(right * q.x + up * q.y - D * mu);
            vec4 surface = blast ? blastSurface(n, distortedR, normalize(q + vec2(0.00001))) : starSurface(n, mu);
            if (blast && distortedR < 0.96) {
                vec4 gas = novaGasVolume(q / max(0.64, 1.0 + warp), BlastAge);
                vec3 volumeColor = gas.rgb / max(gas.a, 0.001);
                surface.rgb = mix(surface.rgb, volumeColor, gas.a * 0.46);
                surface.a = 1.0 - (1.0 - surface.a) * (1.0 - gas.a * 0.40);
            }
            effect = surface.rgb;
            alpha = surface.a;
        }
        float outer = max(0.0, distortedR - 1.0);
        float halo = exp(-outer * (blast ? 7.0 : 5.5)) * smoothstep(0.92, 1.05, distortedR);
        float flow = 0.5;
        if (r < 1.8) flow = novaFbm3(vec3(cos(angle) * 5.0, sin(angle) * 5.0, Time * 0.25));
        float fingers = 0.09 + 0.23 * flow + 0.12 * pow(max(0.0, sin(angle * 11.0 - Time * 1.4)), 7.0);
        float corona = (1.0 - smoothstep(fingers * 0.30, fingers + 0.12, outer)) * halo;
        float filaments = 0.0;
        if (r < 1.8) filaments = pow(novaNoise3(vec3(q * 8.0, Time * 0.35)), 2.0);
        vec3 hot = mix(vec3(1.0, 0.26, 0.025), vec3(1.0, 0.8, 0.36), exp(-outer * 9.0));
        if (blast) hot = mix(vec3(1.0, 0.25, 0.52), vec3(0.35, 1.0, 0.94), flow);
        scene.rgb += hot * corona * (0.34 + filaments) * EventFade * 0.88;

        // Sky-space lens flare with a narrow horizontal streak, never a global wipe.
        float glare = exp(-theta / max(radius * 1.7, 0.012)) * 0.064;
        float stripe = exp(-abs(dot(ray, up)) / max(radius * 0.026, 0.0001))
                     * exp(-theta / max(radius * 3.2, 0.015));
        float flare = blast ? exp(-BlastAge / 3.1) * 0.43 : (0.14 + 0.23 * Charge);
        scene.rgb += hot * (glare + stripe * flare) * EventFade;
    }

    vec3 color = mix(scene.rgb, effect, clamp(alpha * EventFade, 0.0, 1.0));
    if (blast && depth > 0.99995) {
        // Shock fronts originate at the same fixed point in the sky.
        float front = 0.025 + 1.40 * (1.0 - exp(-BlastAge / 5.5));
        float width = 0.009 + 0.019 * (1.0 - exp(-BlastAge / 7.0));
        float first = exp(-pow((theta - front) / width, 2.0));
        float back = exp(-pow((theta - front * 0.76) / (width * 1.45), 2.0));
        vec3 frontColor = mix(vec3(0.42, 1.0, 0.93), vec3(1.0, 0.33, 0.59),
                              0.5 + 0.5 * sin(theta * 14.0 - BlastAge * 0.35));
        color += (frontColor * first + vec3(0.80, 0.42, 1.0) * back * 0.38)
                 * exp(-BlastAge / 13.0) * EventFade * 0.75;
    }

    // Looking at the centre temporarily dazzles the eye; looking elsewhere or
    // having the centre blocked by terrain leaves the scene readable.
    vec4 centerClip = InverseProjection * vec4(0.0, 0.0, 1.0, 1.0);
    vec3 centreRay = normalize((InverseView * vec4(normalize(centerClip.xyz / centerClip.w), 0.0)).xyz);
    float angleToStar = acos(clamp(dot(centreRay, D), -1.0, 1.0));
    float looking = 1.0 - smoothstep(max(AngularRadius * 0.10, 0.004),
                                     max(AngularRadius * 0.80, 0.024), angleToStar);
    vec2 sourceUV = vec2(StarScreenX, StarScreenY);
    float onScreen = step(0.0, sourceUV.x) * step(sourceUV.x, 1.0)
                   * step(0.0, sourceUV.y) * step(sourceUV.y, 1.0);
    float centreVisible = onScreen * step(0.99995,
                            texture(DiffuseDepthSampler, clamp(sourceUV, vec2(0.001), vec2(0.999))).r);
    float preFlash = pow(smoothstep(0.70, 1.0, Charge), 2.0);
    float flash = blast ? exp(-BlastAge * 11.0) * 0.72 : preFlash * 0.90;
    float dazzle = clamp(looking * centreVisible * flash * EventFade * FlashScale, 0.0, 0.90);
    color = mix(color, vec3(1.0, 0.975, 0.94), dazzle);

    fragColor = vec4(clamp(color, 0.0, 1.0), scene.a);
}
