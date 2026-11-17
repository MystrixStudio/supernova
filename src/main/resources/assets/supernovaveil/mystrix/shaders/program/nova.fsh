#version 150
// Plasma surface and pink/turquoise blast adapted from the original supernova shader.
// Scene color -> separate Veil post target -> resolve; sky pixels only, no sky replacement.
uniform sampler2D DiffuseSampler0;
uniform sampler2D DiffuseDepthSampler;
uniform mat4 InverseProjection,InverseView;
uniform vec3 StarDirection;
uniform vec3 CameraWorldPosition;
uniform float Time,Charge,BlastAge,EventFade,AngularRadius,Shake,StarScreenX,StarScreenY,FlashScale,CameraFxStrength;
in vec2 texCoord;
out vec4 fragColor;
// Custom functions have unique names, distinct from GLSL noise1..noise4.
vec3 novaHash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}
float novaGradDot(vec3 i, vec3 f, vec3 o) {
    return dot(novaHash33(i + o) * 2.0 - 1.0, f - o);
}
float novaNoise3(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    vec3 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float n = mix(
        mix(mix(novaGradDot(i, f, vec3(0,0,0)), novaGradDot(i, f, vec3(1,0,0)), u.x),
            mix(novaGradDot(i, f, vec3(0,1,0)), novaGradDot(i, f, vec3(1,1,0)), u.x), u.y),
        mix(mix(novaGradDot(i, f, vec3(0,0,1)), novaGradDot(i, f, vec3(1,0,1)), u.x),
            mix(novaGradDot(i, f, vec3(0,1,1)), novaGradDot(i, f, vec3(1,1,1)), u.x), u.y),
        u.z);
    return clamp(0.5 + 0.65 * n, 0.0, 1.0);
}
const mat3 NOVA_ROT = mat3(0.00, 0.80, 0.60,
                           -0.80, 0.36, -0.48,
                           -0.60, -0.48, 0.64);
float novaFbm5(vec3 p) {
    float a = 0.5, sum = 0.0;
    for (int i = 0; i < 5; i++) {
        sum += a * novaNoise3(p);
        p = NOVA_ROT * p * 2.02 + vec3(13.1, 7.7, 3.3);
        a *= 0.5;
    }
    return clamp(0.484375 + (sum - 0.484375) * 1.5, 0.0, 1.0);
}
float novaFbm3(vec3 p) {
    float a = 0.5, sum = 0.0;
    for (int i = 0; i < 3; i++) {
        sum += a * novaNoise3(p);
        p = NOVA_ROT * p * 2.02 + vec3(13.1, 7.7, 3.3);
        a *= 0.5;
    }
    return clamp(0.4375 + (sum - 0.4375) * 1.5, 0.0, 1.0);
}

// Cost-bounded animated Worley approximation: 8 neighbours instead of 27.
// Preserves the rounded gas cells and palette used by the original shader.
float novaCellular(vec3 p) {
    vec3 base = floor(p - 0.5);
    vec3 fp = p - base;
    float md = 4.0;
    for (int x = 0; x <= 1; x++)
    for (int y = 0; y <= 1; y++)
    for (int z = 0; z <= 1; z++) {
        vec3 g = vec3(float(x), float(y), float(z));
        vec3 point = 0.5 + 0.40 * sin(Time * 0.35 + 6.2831853 * novaHash33(base + g));
        vec3 d = g + point - fp;
        md = min(md, dot(d, d));
    }
    return sqrt(md);
}

float ridge(float v){return 1.0-abs(2.0*v-1.0);}
// Reuse a continuous, frame-rate-independent phase for rotating plasma layers.
vec2 novaSpin(vec2 p, float phase) {
    float co = cos(phase), si = sin(phase);
    return vec2(co * p.x - si * p.y, si * p.x + co * p.y);
}
vec4 starSurface(vec3 n,float mu){
    // la de siempre, pero hecha de gas: el color se arrastra en remolinos suaves (doble deformación), sin celdas ni bordes duros
    float spd = 0.10 + 0.6 * Charge;
    // Solar cells and fissures co-rotate across the star instead of merely
    // increasing scale and flickering in place.
    vec2 rotatingXZ = novaSpin(n.xz, Time * (0.035 + 0.055 * Charge));
    vec3 spinningNormal = vec3(rotatingXZ.x, n.y, rotatingXZ.y);
    vec3 q = spinningNormal * 3.0
           + vec3(0.0, Time * spd * 0.15, Time * spd * 0.1);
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
    col = mix(col, vec3(0.50, 0.09, 0.03), vein * 0.45);
    // Thin solar fissures reveal the pressurized, incandescent interior.
    float fractureNoise = novaFbm3(qd * 3.1 + vec3(Time * 0.07, 6.0, 2.0));
    float fractures = pow(max(0.0, 1.0 - abs(fractureNoise - 0.54) / 0.095), 10.0);
    // A moving ignition boundary reveals fissures across the rotating sphere.
    // Earlier cracks remain darker while the active front exposes bright plasma.
    float longitude = atan(spinningNormal.z, spinningNormal.x);
    float crackCoordinate = fract(longitude / 6.2831853 + 0.5
                                  + 0.055 * sin(spinningNormal.y * 8.0 + Time * 0.13));
    float crackTravel = smoothstep(0.24, 0.94, Charge);
    float crackBehind = smoothstep(-0.08, 0.04, crackTravel - crackCoordinate);
    float crackDistance = (crackTravel - crackCoordinate) / 0.075;
    float crackHead = exp(-crackDistance * crackDistance);
    col *= 1.0 - fractures * crackBehind * 0.24;
    col += vec3(1.0, 0.71, 0.35) * fractures
           * (0.28 * crackBehind + 0.84 * crackHead) * smoothstep(0.15, 0.98, Charge);
    // volumen de gas: lados claros y oscuros de cada nube
    vec3 qh = qd * 2.0;
    float h0 = novaFbm3(qh);
    float h1 = novaFbm3(qh + vec3(0.072, 0.096, 0.0));
    col *= 0.82 + 0.40 * clamp(0.5 + (h0 - h1) * 5.2, 0.0, 1.0);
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
        // The streaming direction twists continuously as the blast unrolls.
        vec2 streaming = novaSpin(cs, T * 0.105 + 0.25 * sin(T * 0.24 + r * 6.0));
        // rayas radiales (efecto de zoom, salen del centro)
        float s1 = novaFbm3(vec3(streaming * 9.0, r * 1.4 - T * 0.35));
        float s2 = novaNoise3(vec3(streaming * 28.0, r * 2.5 - T * 0.6));
        float streak = s1 * 0.65 + s2 * 0.45;

        // vetas moteadas rosa / turquesa, arrastradas hacia fuera
        vec3 q = n * 5.0 + vec3(streaming * r * 2.2, -T * 0.08);
        float w = novaFbm3(q * 0.7 + T * 0.03);
        float m1 = novaFbm5(q + w * 1.7);
        float m2 = novaFbm5(q * 1.8 + w * 2.2 + 7.0);
        float vein = pow(ridge(m1), 5.0);
        float vein2 = pow(ridge(m2), 7.0);
        float which = smoothstep(0.42, 0.58, novaFbm3(n * 2.5 + vec3(T * 0.014, -T * 0.012, 3.0)));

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
        // Expanding internal waves roll along the shock shell while the overall
        // boundary remains smooth and asymmetric.
        float rr = r + edgeN + 0.012 * sin(T * 2.4 - r * 17.0);
        float tealRing = smoothstep(0.78, 0.90, rr) * (1.0 - smoothstep(0.91, 0.945, rr));
        col = mix(col, vec3(0.55, 1.0, 0.93) * (0.85 + 0.3 * streak), tealRing * 0.6);
        float pinkRim = smoothstep(0.945, 0.975, rr);
        col = mix(col, vec3(1.0, 0.25, 0.45) * (0.9 + 0.35 * streak), pinkRim);

        // ---- textura de gas: nubes que se hinchan, remolinos y huecos con volumen (los colores siguen siendo los de arriba)
        vec3 qg = n * 3.4 + vec3(streaming * r * 1.7, -T * 0.09);
        float w1 = novaFbm5(qg * 0.7 + vec3(0.0, T * 0.02, 0.0));
        vec3 qw = qg + (vec3(w1, novaFbm3(qg * 0.7 + 5.0), novaFbm3(qg * 0.7 + 9.0)) - 0.5) * 2.6;
        float dens = novaFbm5(qw * 1.6);
        float bolsa = 1.0 - smoothstep(0.10, 0.70, novaCellular(qw * 2.3));          // bolsas redondas, como coliflor
        float nube = clamp(mix(dens, bolsa, 0.30) * 1.25 - 0.08, 0.0, 1.0);
        // sombreado falso: la luz viene de arriba-izquierda, así cada bulto tiene su lado claro y su lado oscuro
        vec3 qh = qw * 1.6;
        float h0 = novaFbm3(qh);
        float h1 = novaFbm3(qh + vec3(0.06, 0.08, 0.0));
        float luzG = clamp(0.5 + (h0 - h1) * 6.4, 0.0, 1.0);
        col *= 0.80 + 0.40 * luzG;
        col = mix(col, col * vec3(0.74, 0.70, 0.92), (1.0 - smoothstep(0.20, 0.55, nube)) * 0.30);      // huecos más fríos
        col = mix(col, col + vec3(0.18, 0.16, 0.20), smoothstep(0.62, 0.95, nube) * 0.5);
        // Cool, absorbing dust lanes give the gas foreground/background structure.
        float polvo = smoothstep(0.52, 0.80, novaFbm5(qw * 0.8 + 11.0))
                    * smoothstep(0.12, 0.55, r) * (1.0 - smoothstep(0.80, 0.95, r));
        col = mix(col, col * vec3(0.38, 0.22, 0.52), polvo * 0.55);       // crestas más claras
        col = mix(vec3(dot(col, vec3(0.333))), col, 1.25);                                          // que no pierda color
        // hilos finos de gas que se estiran hacia fuera
        float hilo = pow(ridge(novaFbm3(vec3(streaming * 6.0, r * 2.0 - T * 0.25) + qw * 0.4)), 5.0);
        col = mix(col, mix(vec3(0.62, 0.95, 1.0), vec3(1.0, 0.55, 0.75), which), hilo * 0.28 * smoothstep(0.1, 0.5, r));

        // Asymmetric lobe streams drift with different angular velocities.
        float azimuth = atan(cs.y, cs.x);
        float lobeOne = pow(max(0.0, sin(azimuth * 7.0 - T * 0.66)), 6.0);
        float lobeTwo = pow(max(0.0, sin(azimuth * 11.0 + T * 0.38)), 7.0);
        float lobes = (0.27 * lobeOne + 0.16 * lobeTwo)
                    * smoothstep(0.12, 0.55, r) * (1.0 - smoothstep(0.88, 1.0, r));
        col += mix(pinkV, tealV, which) * lobes * exp(-T / 14.0);
        float waveFront = 0.16 + 0.64 * (1.0 - exp(-T / 3.3));
        float deltaFront = (r - waveFront) / 0.11;
        float plasmaPulse = 0.50 + 0.50 * sin(T * 2.8 - r * 16.0 + streak * 3.0);
        float ionization = exp(-deltaFront * deltaFront) * exp(-T / 15.0);
        col += mix(pinkV, tealV, which) * ionization * (0.13 + 0.20 * plasmaPulse);
        col *= 0.94 + 0.10 * plasmaPulse * smoothstep(0.0, 0.9, T);

        // núcleo blanco ardiente
        col += vec3(1.0, 0.98, 1.0) * (exp(-r * 9.0) * 1.1 + exp(-r * 3.0) * 0.15);
        // Only the tiny central ignition is near-white. The plasma shell retains its color.
        float ignition = exp(-max(BlastAge, 0.0) * 2.6);
        col += vec3(1.0, 0.88, 0.77) * ignition * exp(-r * 11.0) * 0.8;

        float alpha = (1.0 - smoothstep(0.985, 1.0, rr)) * mix(0.93, 0.80, smoothstep(0.3, 0.9, r));
        alpha *= 1.0 - 0.45 * smoothstep(0.55, 0.97, r) * (1.0 - nube);
        // Hot plasma gradually opens into a low-density nebular remnant.
        float remnant = smoothstep(10.0, 28.0, T);
        vec3 nebula = mix(vec3(0.76, 0.18, 0.54), vec3(0.17, 0.69, 0.82), which);
        float nebulaDrift = 0.88 + 0.12 * sin(T * 0.32 + r * 11.0 + azimuth * 2.0);
        col = mix(col, nebula * (0.38 + 0.90 * dens) * nebulaDrift, remnant * 0.67);
        alpha *= mix(1.0, 0.27 + 0.53 * nube, remnant);        // el borde se deshilacha un poco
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
    float volumePhase = seconds * 0.075;
    float cp = cos(volumePhase), sp = sin(volumePhase);
    for (int i = 0; i < 6; i++) {
        float z = -extent + (float(i) + 0.5) * dt;
        vec3 p = vec3(planar * 2.8, z * 2.8);
        p.xy = vec2(cp * p.x - sp * p.y, sp * p.x + cp * p.y);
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

// Three twisted magnetic loops projected around the stellar disc.
vec3 novaMagneticArcs(vec2 q, float seconds, float charge) {
    vec3 radiance = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        float f = float(i);
        float angle = f * 2.094395 + seconds * (0.10 + 0.035 * f);
        float cs = cos(angle), sn = sin(angle);
        vec2 p = vec2(cs * q.x - sn * q.y, sn * q.x + cs * q.y);
        float span = 0.58 + 0.10 * f;
        float x = p.x / span;
        float height = 0.25 + (1.04 + 0.12 * sin(seconds * 0.6 + f)) * sqrt(max(0.0, 1.0 - x * x));
        float width = (0.031 + 0.009 * f) * (0.87 + 0.16 * sin(seconds * 1.65 + p.x * 2.7 + f));
        float arc = exp(-abs(p.y - height) / width);
        float ends = 1.0 - smoothstep(0.83, 1.04, abs(x));
        float shimmer = 0.65 + 0.35 * sin(seconds * (3.0 + f) + p.x * 22.0
                                           + 0.38 * sin(seconds * 0.61 + f));
        vec3 tint = mix(vec3(1.0, 0.28, 0.08), vec3(1.0, 0.93, 0.53), 0.5 + 0.5 * sin(f * 2.0));
        // The field lines shear and separate just before the final ignition.
        float split = smoothstep(0.65, 0.96, charge);
        float gaps = pow(0.5 + 0.5 * sin(p.x * 32.0 - seconds * 3.5 + f * 1.7), 8.0);
        float brokenLine = 1.0 - 0.92 * split * gaps;
        radiance += tint * arc * ends * shimmer * brokenLine;
    }
    return radiance * (0.11 + 0.62 * smoothstep(0.10, 0.95, charge));
}
// Four curved prominences peel off the star and migrate independently.
// Trigonometric shapes avoid extra FBM texture fetches on AMD drivers.
vec3 novaPlasmaEruptions(vec2 q, float seconds, float charge) {
    float radius = length(q);
    if (radius < 0.88 || radius > 2.10) return vec3(0.0);
    float azimuth = atan(q.y, q.x);
    vec3 energy = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float index = float(i);
        float phase = index * 1.5707963 + seconds * (0.12 + index * 0.018);
        float angular = atan(sin(azimuth - phase), cos(azimuth - phase));
        float twist = 0.21 * (radius - 1.0) + 0.11 * sin(radius * 6.0
                         - seconds * 1.50 + index * 2.15);
        float delta = (angular - twist) / (0.08 + 0.03 * charge);
        float thread = exp(-delta * delta);
        float reach = 1.47 + 0.25 * sin(seconds * 0.55 + index * 2.3);
        float envelope = smoothstep(0.91, 1.07, radius)
                       * (1.0 - smoothstep(reach - 0.20, reach + 0.23, radius));
        float flicker = 0.65 + 0.35 * sin(seconds * 2.8 + radius * 11.0 + index);
        vec3 tint = mix(vec3(1.0, 0.23, 0.12), vec3(1.0, 0.86, 0.42),
                        0.5 + 0.5 * sin(index * 2.4));
        energy += tint * thread * envelope * flicker;
    }
    return energy * (0.14 + 0.56 * smoothstep(0.24, 0.97, charge));
}
vec3 novaSoftClip(vec3 c) {
    vec3 t = max(c - 0.7, 0.0);
    return min(c, 0.7) + 0.3 * (1.0 - exp(-t / 0.3));
}
float novaIGN(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

// Soft angular rays create broad, cloud-like light shafts with no extra render pass.
// Low-frequency lobes avoid sharp barcode streaks and keep the cost almost constant.
float novaSoftRays(float angle, float seconds) {
    float laneA = 0.5 + 0.5 * cos(angle * 9.0 + seconds * 0.15 + 0.30 * sin(angle * 3.0 + seconds * 0.48));
    float laneB = 0.5 + 0.5 * cos(angle * 17.0 - seconds * 0.37 + 0.44 * sin(angle * 5.0 - seconds * 0.31));
    float breathing = 0.79 + 0.21 * sin(seconds * 1.85 - angle * 2.0);
    return (0.14 + 0.56 * laneA * laneA * laneA
                 + 0.30 * laneB * laneB * laneB * laneB) * breathing;
}

// Lightweight camera-ray integration through world-anchored atmospheric columns.
// Density is constant along StarDirection: shafts stay aligned in world space
// when the camera moves, unlike UV streak overlays.
float novaWorldShaft(vec3 worldPos, vec3 right, vec3 up, float seconds) {
    // Wide ribbons: two smooth sets of bands in the plane perpendicular
    // to the celestial light direction. Their 3D alignment stays fixed.
    vec2 plane = vec2(dot(worldPos, right), dot(worldPos, up)) * 0.030;
    float bentX = plane.x + 0.25 * sin(plane.y * 0.65 + seconds * 0.24);
    float broadWave = 0.5 + 0.5 * sin(bentX * 1.90 + seconds * 0.21);
    float narrowWave = 0.5 + 0.5 * sin((plane.x * 0.40 + plane.y * 0.70) * 3.60
                                       - seconds * 0.15);
    float broad = smoothstep(0.52, 0.92, broadWave);
    float narrow = smoothstep(0.67, 0.98, narrowWave);
    float drift = 0.84 + 0.16 * sin(seconds * 1.20 + plane.x * 0.60);
    return clamp((0.80 * broad + 0.36 * narrow - 0.24) * drift, 0.0, 1.0);
}

// Camera-facing flare, morphing plasma and expanding sky shock fronts. The light
// falling on blocks is rendered independently by NovaLighting's Veil directional light.
void main(){
    // VEIL CAMERA LENS: small, time-synchronized shock fronts. All coordinates
    // are screen UVs, unlike the fixed world-space direction of the supernova.
    // The effect fades when the projected star leaves the view; it never paints
    // an opaque white overlay across the frame or over Minecraft's HUD.
    float lensImpact = 0.0;
    float lensRing = 0.0;
    vec2 lensDirection = vec2(0.0);
    vec2 lensSource = vec2(StarScreenX, StarScreenY);
    vec2 lensSize = vec2(textureSize(DiffuseSampler0, 0));
    float lensAspect = lensSize.x / max(lensSize.y, 1.0);
    if (CameraFxStrength > 0.001 && EventFade > 0.001) {
        if (BlastAge >= 0.0) {
            float age = BlastAge;
            float firstKick = exp(-age * 4.6);
            float echoA = (age - 0.66) / 0.29;
            float echoB = (age - 1.48) / 0.44;
            lensImpact = (firstKick + 0.30 * exp(-echoA * echoA)
                         + 0.17 * exp(-echoB * echoB))
                         * CameraFxStrength * EventFade;
            // Do not pull a ring in from an imaginary origin when the star is
            // behind the camera or far offscreen.
            if (lensSource.x > -0.12 && lensSource.x < 1.12
                && lensSource.y > -0.12 && lensSource.y < 1.12) {
                vec2 fromStar = (texCoord - lensSource) * vec2(lensAspect, 1.0);
                float radial = length(fromStar);
                lensDirection = fromStar / max(radial, 0.0001);
                lensDirection.x /= lensAspect;
                // Nonlinear travel + broader echo, both decelerating smoothly.
                float front = 0.035 + 0.91 * (1.0 - exp(-age * 1.36));
                float width = 0.037 + 0.033 * (1.0 - exp(-age * 0.84));
                float distanceA = (radial - front) / width;
                float distanceB = (radial - front * 0.77) / (width * 1.50);
                lensRing = (exp(-distanceA * distanceA)
                           + 0.36 * exp(-distanceB * distanceB))
                           * exp(-age / 2.65) * CameraFxStrength * EventFade;
            }
        } else {
            // Light lens pressure while the star collapses: never a full-frame flash.
            lensImpact = 0.045 * pow(Charge, 4.0)
                         * (0.65 + 0.35 * sin(Time * 7.5))
                         * CameraFxStrength * EventFade;
        }
    }
    vec2 jitter = vec2(sin(Time * 57.0) + 0.5 * sin(Time * 91.0),
                        cos(Time * 63.0)) * Shake * 0.0016;
    // Distort sampled world and its matching depth/rays together so the sky
    // appears anchored while the camera lens briefly refracts the whole scene.
    vec2 lensWarp = lensDirection * (0.0025 * lensRing + 0.0004 * lensImpact);
    vec2 uv = clamp(texCoord + jitter + lensWarp, vec2(0.001), vec2(0.999));
    vec4 scene = texture(DiffuseSampler0, uv);
    float depth = texture(DiffuseDepthSampler, uv).r;
    // Two extra color fetches only when the camera is hit and geometry is
    // present. The star itself keeps its original HDR-like plasma palette.
    if (depth < 0.99995 && lensImpact + lensRing > 0.002) {
        float fringe = min(0.00145, 0.00065 * lensImpact + 0.0011 * lensRing);
        vec2 shift = lensDirection * fringe;
        scene.r = mix(scene.r, texture(DiffuseSampler0,
                      clamp(uv + shift, vec2(0.001), vec2(0.999))).r, 0.84);
        scene.b = mix(scene.b, texture(DiffuseSampler0,
                      clamp(uv - shift, vec2(0.001), vec2(0.999))).b, 0.84);
    }
    vec4 clip = InverseProjection * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 ray = normalize((InverseView * vec4(normalize(clip.xyz / clip.w), 0.0)).xyz);
    vec3 D = normalize(StarDirection);
    float theta = acos(clamp(dot(ray, D), -1.0, 1.0));
    bool blast = BlastAge >= 0.0;

    // Scale is only the envelope. Independent angular turbulence tears and twists
    // the outward-moving front instead of drawing a uniformly scaled sphere.
    float collapse = mix(1.0, 0.14, pow(Charge, 2.4));
    // Accelerate out of ignition with zero initial speed, then settle into
    // a long deceleration instead of a purely scaled linear shell.
    float blastSeconds = max(BlastAge, 0.0);
    float growth = 1.0 - exp(-pow(blastSeconds / 6.2, 1.30));
    float maxRadius = min(1.20, AngularRadius * 6.2);
    float radius = AngularRadius * collapse;
    if (blast) radius = mix(AngularRadius * 0.14, maxRadius, growth);
    if (!blast) radius *= 1.0 + (0.022 + Charge * 0.046) * sin(Time * (2.1 + Charge * 26.0));

    vec3 up = vec3(0.0, 1.0, 0.0);
    if (abs(D.y) > 0.98) up = vec3(0.0, 0.0, 1.0);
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
            float expandingRipple = sin(r * 19.0 - BlastAge * 4.3 + angle * 3.0)
                                  * exp(-BlastAge / 9.0);
            float wake = smoothstep(0.0, 0.65, BlastAge);
            warp = wake * ((eddy - 0.48) * 0.31 + rays * 0.13
                          + shear * 0.055 + expandingRipple * 0.032);
        }
        float distortedR = r / max(0.64, 1.0 + warp);
        if (distortedR < 1.0) {
            float mu = sqrt(max(0.0, 1.0 - distortedR * distortedR));
            vec3 n = normalize(right * q.x + up * q.y - D * mu);
            vec4 surface;
            if (blast) surface = blastSurface(n, distortedR, normalize(q + vec2(0.00001)));
            else surface = starSurface(n, mu);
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
        // Keep numeric falloff separate from branch selection: Veil's expression rewriting
        // must never turn a bool-valued condition into float * bool in GLSL.
        float haloFalloff = 5.5;
        if (blast) haloFalloff = 7.0;
        float halo = exp(-outer * haloFalloff) * smoothstep(0.92, 1.05, distortedR);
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
        float flare = 0.14 + 0.23 * Charge;
        if (blast) flare = exp(-BlastAge / 3.1) * 0.43;
        scene.rgb += hot * (glare + stripe * flare) * EventFade;
    }

    vec3 color = mix(scene.rgb, effect, clamp(alpha * EventFade, 0.0, 1.0));

    // Apply the central glow AFTER the surface blend. Applying it to scene.rgb
    // earlier made the opaque plasma overwrite its own illumination.
    if (depth > 0.99995 && dot(ray, D) > 0.0 && theta < 1.50) {
        float reach = min(0.90, max(AngularRadius * 4.4, 0.22));
        float coreRadius = max(AngularRadius * 0.42, 0.04);
        vec3 rayColor = vec3(1.0, 0.87, 0.67);
        if (blast) {
            reach = min(0.98, max(AngularRadius * 7.0, 0.35));
            coreRadius = max(AngularRadius * 0.78, 0.075);
            rayColor = vec3(0.97, 0.88, 1.0);
        }
        float xCore = theta / coreRadius;
        float luminousCore = exp(-xCore * xCore);
        float broadBloom = exp(-theta / max(coreRadius * 2.6, 0.10));
        float shaftFade = (1.0 - smoothstep(0.75, 1.50, theta))
                        * exp(-theta / reach);
        float softShafts = novaSoftRays(angle, Time);
        // Fade the long shafts gently at the frame edges instead of ending
        // as a hard bright line when the star moves partly outside the view.
        float edgeDistance = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
        float beamEdge = smoothstep(0.0, 0.085, edgeDistance);
        color += rayColor * (0.96 * luminousCore + 0.30 * broadBloom
                          + 0.66 * shaftFade * softShafts * beamEdge) * EventFade;
    }
    if (!blast && depth > 0.99995 && r < 2.25) {
        color += novaMagneticArcs(q, Time, Charge) * EventFade;
        color += novaPlasmaEruptions(q, Time, Charge) * EventFade;
    }
    if (blast && depth > 0.99995) {
        // Shock fronts originate at the same fixed point in the sky.
        float front = 0.025 + 1.40 * (1.0 - exp(-BlastAge / 5.5));
        float width = 0.009 + 0.019 * (1.0 - exp(-BlastAge / 7.0));
        float dF = (theta - front) / width;
        float first = exp(-dF * dF);
        float dB = (theta - front * 0.76) / (width * 1.45);
        float back = exp(-dB * dB);
        // An independently rippling ionization shell trails both shock rings.
        float ripple = 0.021 * sin(angle * 8.0 - BlastAge * 1.1)
                     + 0.009 * sin(angle * 15.0 + BlastAge * 0.54);
        float dInner = (theta - front * 0.55 - ripple) / (width * 2.20);
        float inner = exp(-dInner * dInner);
        vec3 frontColor = mix(vec3(0.42, 1.0, 0.93), vec3(1.0, 0.33, 0.59),
                              0.5 + 0.5 * sin(theta * 14.0 - BlastAge * 0.35));
        color += (frontColor * first + vec3(0.80, 0.42, 1.0) * back * 0.38
                  + vec3(0.44, 0.97, 0.94) * inner * 0.26)
                 * exp(-BlastAge / 13.0) * EventFade * 0.75;
    }

    // Directional shafts IN the world. Stop at scene depth so beams cannot
    // shine through nearby blocks; only two cheap analytic samples per pixel.
    // This is a low-cost atmospheric approximation, complementing the actual
    // directional Veil light on blocks.
    if (depth < 0.99995 && dot(ray, D) > 0.25 && EventFade > 0.001) {
        vec4 localHit = InverseProjection * vec4(uv * 2.0 - 1.0,
                                                  depth * 2.0 - 1.0, 1.0);
        float hitDistance = length(localHit.xyz / max(abs(localHit.w), 0.0001));
        float pathLength = min(hitDistance, 96.0);
        float pathWeight = smoothstep(4.0, 46.0, pathLength);
        if (pathWeight > 0.001) {
            vec3 a = CameraWorldPosition + ray * (pathLength * 0.32);
            vec3 b = CameraWorldPosition + ray * (pathLength * 0.78);
            float shaftA = novaWorldShaft(a, right, up, Time);
            float shaftB = novaWorldShaft(b, right, up, Time);
            float alignment = 0.22 + 0.78 * smoothstep(0.25, 0.96, dot(ray, D));
            float pulse = 0.84 + 0.16 * sin(Time * 1.85);
            vec3 atmosphere = vec3(1.0, 0.70, 0.42);
            if (blast) atmosphere = vec3(0.89, 0.60, 0.97);
            float ribbonLight = min(0.20,
                    (0.55 * shaftA + 0.45 * shaftB) * 0.21
                    * alignment * pathWeight * pulse * EventFade);
            color += atmosphere * ribbonLight;
        }
    }

    // Only compress the sky's highlights; keep terrain's lighting untouched.
    if (depth > 0.99995) color = novaSoftClip(color);

    // Looking at the centre temporarily dazzles the eye; looking elsewhere or
    // having the centre blocked by terrain leaves the scene readable.
    vec4 centerClip = InverseProjection * vec4(0.0, 0.0, 1.0, 1.0);
    vec3 centreRay = normalize((InverseView * vec4(normalize(centerClip.xyz / centerClip.w), 0.0)).xyz);
    float angleToStar = acos(clamp(dot(centreRay, D), -1.0, 1.0));
    float looking = 1.0 - smoothstep(max(AngularRadius * 0.18, 0.018),
                                     max(AngularRadius * 1.75, 0.16), angleToStar);
    vec2 sourceUV = vec2(StarScreenX, StarScreenY);
    float onScreen = step(0.0, sourceUV.x) * step(sourceUV.x, 1.0)
                   * step(0.0, sourceUV.y) * step(sourceUV.y, 1.0);
    float dazzle = 0.0;
    if (looking > 0.0 && onScreen > 0.5) {
        // Clouds near the exact projected centre must not cancel the effect
        // while the player can still see the luminous source at the crosshair.
        float sourceSky = step(0.99995,
                   texture(DiffuseDepthSampler, clamp(sourceUV, vec2(0.001), vec2(0.999))).r);
        float crosshairSky = step(0.99995,
                   texture(DiffuseDepthSampler, vec2(0.5, 0.5)).r);
        float sourceVisible = max(sourceSky, crosshairSky * looking);
        // The old exponential vanished almost instantly after detonation:
        // this is a stare-only glare for the FULL lifetime of the supernova.
        float sourceIntensity = 0.83 + 0.16 * Charge;
        if (blast) sourceIntensity = 1.0;
        dazzle = clamp(pow(looking, 1.30) * sourceVisible
                      * sourceIntensity * EventFade * FlashScale, 0.0, 0.98);
    }
    // Never use dazzle as a fullscreen white interpolation: that erased the
    // world, clouds and the star texture even when the player was only looking
    // near the source. The strong part is a LOCAL glare centered on the star.
    vec2 screenSize = vec2(textureSize(DiffuseSampler0, 0));
    vec2 glareDelta = uv - sourceUV;
    glareDelta.x *= screenSize.x / max(screenSize.y, 1.0);
    float gazeRadius = max(AngularRadius * 0.90, 0.095);
    if (blast) gazeRadius = max(AngularRadius * 1.15, 0.14);
    float localGlare = exp(-dot(glareDelta, glareDelta) / (gazeRadius * gazeRadius));
    // At maximum gaze, only ~5% of the whole frame brightens; most of the
    // exposure remains confined around the celestial body.
    float whiteOverlay = clamp(dazzle * (0.045 + 0.48 * localGlare), 0.0, 0.52);
    color = mix(color, vec3(1.0, 0.98, 0.96), whiteOverlay);


    // Lens exposure and peripheral shadow: small temporary contrasts so the
    // scene remains readable even when the supernova covers the entire sky.
    if (lensImpact + lensRing > 0.002) {
        vec2 fromCenter = (texCoord - vec2(0.5)) * vec2(lensAspect, 1.0);
        float periphery = smoothstep(0.22, 0.92, length(fromCenter));
        float darkEdge = min(0.20, 0.16 * lensImpact + 0.055 * lensRing) * periphery;
        color *= 1.0 - darkEdge;
        // Animated cyan/pink rim from the moving shock front; preserve texture.
        vec3 lensTint = mix(vec3(0.37, 0.88, 1.0), vec3(1.0, 0.44, 0.76),
                            0.5 + 0.5 * sin(Time * 1.75));
        color += lensTint * min(0.105, 0.105 * lensRing) * (1.0 - 0.35 * periphery);
        color *= 1.0 + 0.045 * lensImpact * (1.0 - 0.65 * periphery);
    }

    // One-LSB animated dither reduces banding in smooth halos on LDR targets.
    if (depth > 0.99995)
        color += (novaIGN(gl_FragCoord.xy + floor(mod(Time * 60.0, 64.0)) * 5.588238) - 0.5) / 255.0;
    fragColor = vec4(clamp(color, 0.0, 1.0), scene.a);
}
