package com.example.render

import android.opengl.GLES30
import android.util.Log

object GlShaders {
    private const val TAG = "GlShaders"

    // =========================================================================
    // SHARED PRIVATE GLSL SNIPPETS & BUILDERS
    // =========================================================================
    private const val GLSL_TONEMAP_GAMMA = """
        vec3 acesFilm(vec3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        vec3 toneMapAndGamma(vec3 color) {
            color = acesFilm(color);
            return pow(color, vec3(1.0 / 2.2));
        }
    """

    private const val GLSL_PBR_LIGHTING_UNIFORMS = """
        uniform vec3 uCameraPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;

        uniform int uNumLights;
        uniform vec4 uLightPosRad[8];
        uniform vec3 uLightCol[8];
    """

    private const val GLSL_SHADOW_UNIFORMS = """
        uniform sampler2D uShadowMap;
        uniform float uShadowEnabled;
        uniform vec2 uShadowTexelSize;
    """

    private const val GLSL_PBR_MATH = """
        const float PI = 3.14159265;

        vec3 srgbToLinear(vec3 c) {
            return c * (c * (c * 0.305306011 + 0.682171111) + 0.012522278);
        }

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a = roughness * roughness;
            float a2 = a * a;
            float NdotH = max(dot(N, H), 0.0);
            float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
            return a2 / (PI * denom * denom + 0.0001);
        }

        float pointLightAttenuation(float dist, float radius) {
            float atten = 1.0 - (dist / radius);
            return atten * atten;
        }
    """

    private const val GLSL_SHADOW_PCF = """
        float sampleShadowPCF(vec4 lightSpacePos, vec3 N, vec3 L) {
            if (uShadowEnabled < 0.5) return 1.0;
            vec3 proj = lightSpacePos.xyz / lightSpacePos.w * 0.5 + 0.5;
            if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) {
                return 1.0;
            }
            float cosTheta = max(dot(N, L), 0.0);
            float bias = max(0.0045 * (1.0 - cosTheta), 0.0012);
            float depth = proj.z - bias;
            float lit = 0.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2(-0.75, -0.25) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2( 0.75,  0.25) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2(-0.25,  0.75) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2( 0.25, -0.75) * uShadowTexelSize).r) ? 0.0 : 1.0;
            float edge = min(min(proj.x, 1.0 - proj.x), min(proj.y, 1.0 - proj.y));
            float fade = smoothstep(0.0, 0.08, edge);
            return mix(1.0, lit * 0.25, fade);
        }
    """

    private fun buildModelVertexShader(
        includeLocalDir: Boolean,
        includeUv: Boolean,
        normalizeNormal: Boolean,
        includeLightSpacePos: Boolean = false,
    ): String {
        val uvIn = if (includeUv) "\n        layout(location = 2) in vec2 aUv;" else ""
        val lightViewProjUniform = if (includeLightSpacePos) "\n        uniform mat4 uLightViewProj;" else ""
        val localDirOut = if (includeLocalDir) "\n        out vec3 vLocalDir;" else ""
        val uvOut = if (includeUv) "\n        out vec2 vUv;" else ""
        val lightSpacePosOut = if (includeLightSpacePos) "\n        out vec4 vLightSpacePos;" else ""
        val localDirAssign = if (includeLocalDir) "\n            vLocalDir = normalize(aPos);" else ""
        val normalExpr =
            if (normalizeNormal) {
                "normalize(mat3(uModel) * aNormal)"
            } else {
                "mat3(uModel) * aNormal"
            }
        val uvAssign = if (includeUv) "\n            vUv = aUv;" else ""
        val lightSpacePosAssign = if (includeLightSpacePos) "\n            vLightSpacePos = uLightViewProj * wp;" else ""
        return """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;$uvIn

        uniform mat4 uModel;
        uniform mat4 uViewProj;$lightViewProjUniform
$localDirOut
        out vec3 vWorldPos;
        out vec3 vNormal;$uvOut$lightSpacePosOut

        void main() {$localDirAssign
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vNormal = $normalExpr;$uvAssign$lightSpacePosAssign
            gl_Position = uViewProj * wp;
        }
    """
    }

    // =========================================================================
    // 1. ATMOSPHERIC SKY DOME SHADER
    // =========================================================================
    const val SKY_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aPos;
        out vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.999, 1.0);
        }
    """

    const val SKY_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;
        uniform vec3 uSkyZenith;
        uniform vec3 uSkyHorizon;
        uniform vec3 uSunColor;
        uniform vec2 uSunScreenPos;
        uniform float uDustIntensity;
        uniform float uTime;
        out vec4 fragColor;

        void main() {
            float h = clamp(vUv.y, 0.0, 1.0);
            float curve = pow(h, 0.58);
            vec3 sky = mix(uSkyHorizon, uSkyZenith, curve);

            // Subtle atmospheric dust strata bands near horizon
            float band = sin(vUv.x * 9.0 + uTime * 0.18) * 0.5 + 0.5;
            float haze = exp(-h * 4.2) * (0.28 + uDustIntensity * 0.48) * (0.85 + 0.15 * band);
            sky = mix(sky, uSkyHorizon * 1.18, clamp(haze, 0.0, 0.85));

            // Solar / lunar atmospheric scatter halo
            vec2 d = (vUv - uSunScreenPos) * vec2(1.78, 1.0);
            float dist = length(d);
            float halo = exp(-dist * 3.8) * 0.55 + exp(-dist * 18.0) * 1.1;
            sky += uSunColor * halo;

            fragColor = vec4(sky, 1.0);
        }
    """

    // =========================================================================
    // 2. DESERT CANYON TERRAIN PBR SHADER (SURFACE MAPS + 4-TAP PCF SHADOWS + CRATERS)
    // =========================================================================
    const val TERRAIN_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;

        uniform mat4 uViewProj;
        uniform mat4 uLightViewProj;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec4 vLightSpacePos;

        void main() {
            vWorldPos = aPos;
            vNormal = aNormal;
            vLightSpacePos = uLightViewProj * vec4(aPos, 1.0);
            gl_Position = uViewProj * vec4(aPos, 1.0);
        }
    """

    const val TERRAIN_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec4 vLightSpacePos;

        uniform sampler2D uGroundTex;
        uniform sampler2D uCliffTex;
        uniform sampler2D uGroundSurfaceTex;
        uniform sampler2D uCliffSurfaceTex;
$GLSL_SHADOW_UNIFORMS
$GLSL_PBR_LIGHTING_UNIFORMS
        uniform int uNumCraters;
        uniform vec4 uCraters[14];

        out vec4 fragColor;
$GLSL_PBR_MATH
$GLSL_SHADOW_PCF
        void main() {
            vec3 Ngeom = normalize(vNormal);

            // Slope-based blend between wind-rippled canyon sand and layered cliff sandstone
            float cliffFactor = smoothstep(0.62, 0.90, 1.0 - Ngeom.y);
            vec2 groundUv = vWorldPos.xz * 0.095;
            vec2 cliffUv = vec2((vWorldPos.x + vWorldPos.z) * 0.085, vWorldPos.y * 0.19);
            vec2 cliffDdx = dFdx(cliffUv);
            vec2 cliffDdy = dFdy(cliffUv);

            vec3 groundCol = srgbToLinear(texture(uGroundTex, groundUv).rgb);
            vec3 groundSurf = texture(uGroundSurfaceTex, groundUv).rgb;
            vec2 surfNormalXY = groundSurf.rg * 2.0 - 1.0;
            float surfRough = groundSurf.b;

            // Macro desert color variation across terrain elevation
            float macroVar = 0.88 + 0.18 * sin(vWorldPos.x * 0.08) * cos(vWorldPos.z * 0.07);
            vec3 albedo = groundCol * macroVar;
            if (cliffFactor > 0.001) {
                vec3 cliffCol = srgbToLinear(textureGrad(uCliffTex, cliffUv, cliffDdx, cliffDdy).rgb);
                vec3 cliffSurf = textureGrad(uCliffSurfaceTex, cliffUv, cliffDdx, cliffDdy).rgb;
                float strataTint = 0.85 + 0.22 * sin(vWorldPos.y * 2.1 + vWorldPos.z * 0.12);
                albedo = mix(albedo, cliffCol * strataTint, cliffFactor);
                surfNormalXY = mix(surfNormalXY, cliffSurf.rg * 2.0 - 1.0, cliffFactor);
                surfRough = mix(surfRough, cliffSurf.b, cliffFactor);
            }

            // Concrete bunker pad ring around the silo (0, 14.5)
            float siloDist = length(vWorldPos.xz - vec2(0.0, 14.5));
            float padMask = 1.0 - smoothstep(4.6, 6.2, siloDist);
            vec3 concrete = vec3(0.16, 0.17, 0.19) * (0.9 + 0.1 * sin(siloDist * 6.0));
            albedo = mix(albedo, concrete, padMask * 0.85);

            // Perturb surface normal from runtime-derived tangent-space Sobel normal map
            vec3 refAxis = abs(Ngeom.z) < 0.99 ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
            vec3 T = normalize(cross(refAxis, Ngeom));
            vec3 B = cross(Ngeom, T);
            float normalScale = mix(0.85, 0.30, padMask);
            vec2 nXY = surfNormalXY * normalScale;
            float nZ = sqrt(max(1.0 - dot(nXY, nXY), 0.04));
            vec3 N = normalize(T * nXY.x + B * nXY.y + Ngeom * nZ);

            // Dynamic explosion scorch craters & cooling incandescent embers
            vec3 craterEmissive = vec3(0.0);
            float scorch = 0.0;
            for (int i = 0; i < 14; i++) {
                if (i >= uNumCraters) break;
                vec4 c = uCraters[i];
                vec2 diff = vWorldPos.xz - c.xy;
                float dSq = dot(diff, diff);
                float rSq = c.z * c.z;
                if (dSq < rSq) {
                    float d = sqrt(dSq);
                    float normD = d / c.z;
                    float fall = 1.0 - smoothstep(0.15, 1.0, normD);
                    scorch = max(scorch, fall * 0.82);
                    float glow = (1.0 - smoothstep(0.0, 0.58, normD)) * c.w;
                    craterEmissive += vec3(2.8, 0.65, 0.12) * glow;
                }
            }
            albedo *= (1.0 - scorch * 0.78);

            // PBR directional sunlight (Cook-Torrance GGX) with 4-tap PCF shadow map
            vec3 V = normalize(uCameraPos - vWorldPos);
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float roughness = clamp(mix(mix(0.42, 0.94, surfRough), 0.58, padMask) + cliffFactor * 0.06, 0.22, 0.96);
            float spec = distributionGGX(N, H, roughness) * 0.08;
            float shadow = sampleShadowPCF(vLightSpacePos, Ngeom, L);
            vec3 direct = (albedo / PI + vec3(spec)) * uSunColor * uSunIntensity * NdotL * shadow;

            // Crevice / canyon elevation AO + hemisphere sky-ground ambient
            float ao = clamp(0.68 + 0.32 * smoothstep(-0.5, 4.5, vWorldPos.y), 0.55, 1.0);
            vec3 hemi = mix(uAmbientGround, uAmbientSky, N.y * 0.5 + 0.5);
            vec3 color = direct + albedo * hemi * ao;

            // Real-time dynamic point lights (missiles, explosions, orbital laser, shield glow)
            for (int i = 0; i < 8; i++) {
                if (i >= uNumLights) break;
                vec3 lPos = uLightPosRad[i].xyz;
                float lRad = uLightPosRad[i].w;
                vec3 toL = lPos - vWorldPos;
                float dSq = dot(toL, toL);
                float rSq = lRad * lRad;
                if (dSq < rSq) {
                    float dist = sqrt(dSq);
                    vec3 lDir = toL / max(dist, 0.001);
                    float atten = pointLightAttenuation(dist, lRad);
                    float ndl = max(dot(N, lDir), 0.08);
                    vec3 pH = normalize(V + lDir);
                    float pSpec = distributionGGX(N, pH, roughness) * 0.12;
                    color += (albedo / PI + vec3(pSpec)) * uLightCol[i] * ndl * atten * 2.4;
                }
            }

            color += craterEmissive;

            // Exponential atmospheric distance + low-valley dust fog
            float camDist = length(uCameraPos - vWorldPos);
            float heightFog = exp(-max(vWorldPos.y, 0.0) * 0.12);
            float fogFactor = 1.0 - exp(-camDist * uFogDensity * (0.72 + 0.45 * heightFog));
            color = mix(color, uFogColor, clamp(fogFactor, 0.0, 0.92));

            fragColor = vec4(color, 1.0);
        }
    """

    // =========================================================================
    // 3. METALLIC ENTITY PBR SHADER (SURFACE MAPS + SKYSCRAPER WINDOWS + 4-TAP PCF SHADOWS)
    // =========================================================================
    val ENTITY_VERTEX =
        buildModelVertexShader(
            includeLocalDir = false,
            includeUv = true,
            normalizeNormal = false,
            includeLightSpacePos = true,
        )

    const val ENTITY_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vUv;
        in vec4 vLightSpacePos;

        uniform sampler2D uArmorTex;
        uniform sampler2D uArmorSurfaceTex;
$GLSL_SHADOW_UNIFORMS
        uniform vec3 uAlbedo;
        uniform vec3 uEmissive;
        uniform float uMetallic;
        uniform float uRoughness;
        uniform float uTexMix;

        uniform float uFacadeMode;
        uniform vec3 uFacadeParams;
        uniform vec3 uFacadeGlowColor;
$GLSL_PBR_LIGHTING_UNIFORMS
        out vec4 fragColor;
$GLSL_PBR_MATH
$GLSL_SHADOW_PCF
        float geometrySchlickGGX(float NdotV, float roughness) {
            float r = roughness + 1.0;
            float k = (r * r) / 8.0;
            return NdotV / (NdotV * (1.0 - k) + k + 0.0001);
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            float x = clamp(1.0 - cosTheta, 0.0, 1.0);
            float x2 = x * x;
            return F0 + (1.0 - F0) * (x2 * x2 * x);
        }

        float hash21(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
        }

        vec3 perturbNormal(vec3 N, vec3 worldPos, vec2 uv, vec2 normalXY, float strength) {
            vec3 dp1 = dFdx(worldPos);
            vec3 dp2 = dFdy(worldPos);
            vec2 duv1 = dFdx(uv);
            vec2 duv2 = dFdy(uv);
            vec3 dp2perp = cross(dp2, N);
            vec3 dp1perp = cross(N, dp1);
            vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
            vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
            float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-6);
            vec2 nXY = normalXY * strength;
            float nZ = sqrt(max(1.0 - dot(nXY, nXY), 0.04));
            return normalize(T * (invmax * nXY.x) + B * (invmax * nXY.y) + N * nZ);
        }
        void main() {
            vec3 Ngeom = normalize(vNormal);
            vec3 N = Ngeom;
            vec3 V = normalize(uCameraPos - vWorldPos);

            vec3 baseColor = uAlbedo;
            float metallic = clamp(uMetallic, 0.0, 1.0);
            float roughness = clamp(uRoughness, 0.12, 0.95);
            vec3 facadeEmissive = vec3(0.0);
            float envReflectBoost = 1.0;

            if (uFacadeMode > 0.5) {
                if (abs(Ngeom.y) < 0.55) {
                    vec2 gridUv = vUv * uFacadeParams.xy;
                    vec2 cell = floor(gridUv);
                    vec2 f = fract(gridUv);

                    float mullionX = smoothstep(0.08, 0.15, f.x) * (1.0 - smoothstep(0.85, 0.92, f.x));
                    float mullionY = smoothstep(0.14, 0.22, f.y) * (1.0 - smoothstep(0.79, 0.87, f.y));
                    float isGlass = mullionX * mullionY;

                    vec2 seedOffset = vec2(uFacadeParams.z * 13.7, uFacadeParams.z * 29.3);
                    float roomRnd = hash21(cell + seedOffset);
                    float floorBand = hash21(vec2(cell.y, uFacadeParams.z * 7.1));
                    float litMask = step(0.46, roomRnd) * step(0.16, floorBand);

                    // Subtle interior ceiling-to-floor brightness gradient
                    float interiorGrad = 0.65 + 0.35 * (1.0 - f.y);
                    vec3 warmOffice = vec3(1.0, 0.80, 0.48);
                    vec3 roomTint = mix(warmOffice, uFacadeGlowColor, step(0.68, fract(roomRnd * 11.3)));
                    float brightness = (0.75 + 0.55 * fract(roomRnd * 19.7)) * interiorGrad;

                    vec3 mullionCol = uAlbedo * 0.26;
                    vec3 glassCol = uAlbedo * 0.20 + vec3(0.03, 0.05, 0.08);
                    baseColor = mix(mullionCol, glassCol, isGlass);
                    roughness = mix(0.64, 0.08, isGlass);
                    metallic = mix(0.68, 0.14, isGlass);
                    envReflectBoost = mix(0.85, 2.15, isGlass);
                    facadeEmissive = roomTint * (litMask * isGlass * brightness * 1.45);
                } else {
                    // Dark architectural rooftop slab
                    baseColor = uAlbedo * 0.42;
                    roughness = 0.72;
                    metallic = 0.35;
                }
            } else if (uTexMix > 0.001) {
                vec3 texSample = srgbToLinear(texture(uArmorTex, vUv * 1.4).rgb);
                vec3 surfSample = texture(uArmorSurfaceTex, vUv * 1.4).rgb;
                // Combine brushed gunmetal detail with unit/skin albedo
                baseColor = mix(uAlbedo, uAlbedo * (texSample * 2.15 + 0.18), uTexMix);
                vec2 normalXY = surfSample.rg * 2.0 - 1.0;
                N = perturbNormal(Ngeom, vWorldPos, vUv * 1.4, normalXY, 0.55 * uTexMix);
                roughness = clamp(mix(roughness, roughness * (0.62 + surfSample.b * 0.76), uTexMix), 0.12, 0.95);
            }

            vec3 F0 = mix(vec3(0.04), baseColor, metallic);
            if (uFacadeMode > 0.5 && abs(Ngeom.y) < 0.55) {
                // Boost glass dielectric reflectance for crisp skyline Fresnel
                F0 = max(F0, vec3(0.10));
            }

            // Directional Sun PBR + 4-tap PCF shadow map
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float D = distributionGGX(N, H, roughness);
            float G = geometrySchlickGGX(NdotV, roughness) * geometrySchlickGGX(NdotL, roughness);
            vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

            vec3 spec = (D * G * F) / (4.0 * NdotV * NdotL + 0.001);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
            float shadow = sampleShadowPCF(vLightSpacePos, Ngeom, L);
            vec3 color = (kD * baseColor / PI + spec) * uSunColor * uSunIntensity * NdotL * shadow;

            // Hemisphere environment reflection + metallic/glass sky bounce
            vec3 R = reflect(-V, N);
            vec3 envRefl = mix(uAmbientGround, uAmbientSky * 1.45, R.y * 0.5 + 0.5);
            vec3 hemi = mix(uAmbientGround, uAmbientSky, N.y * 0.5 + 0.5);
            vec3 fresnelEnv = fresnelSchlick(NdotV, F0);
            color += baseColor * (1.0 - metallic) * hemi + envRefl * fresnelEnv * (1.1 - roughness * 0.65) * envReflectBoost;

            // Dynamic point lights
            for (int i = 0; i < 8; i++) {
                if (i >= uNumLights) break;
                vec3 lPos = uLightPosRad[i].xyz;
                float lRad = uLightPosRad[i].w;
                vec3 toL = lPos - vWorldPos;
                float dSq = dot(toL, toL);
                float rSq = lRad * lRad;
                if (dSq < rSq) {
                    float dist = sqrt(dSq);
                    vec3 lDir = toL / max(dist, 0.001);
                    float ndl = dot(N, lDir);
                    if (ndl > 0.0) {
                        float atten = pointLightAttenuation(dist, lRad);
                        vec3 pH = normalize(V + lDir);
                        float pD = distributionGGX(N, pH, roughness);
                        vec3 pF = fresnelSchlick(max(dot(pH, V), 0.0), F0);
                        color += ((1.0 - metallic) * baseColor / PI + pD * pF * 0.35) * uLightCol[i] * ndl * atten * 2.8;
                    }
                }
            }

            color += uEmissive;
            color += facadeEmissive;

            float camDist = length(uCameraPos - vWorldPos);
            float fogFactor = 1.0 - exp(-camDist * uFogDensity * 0.78);
            color = mix(color, uFogColor, clamp(fogFactor, 0.0, 0.85));

            fragColor = vec4(color, 1.0);
        }
    """

    // =========================================================================
    // 3B. SINGLE-CASCADE DIRECTIONAL SHADOW MAP DEPTH SHADER
    // =========================================================================
    const val SHADOW_DEPTH_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;

        uniform mat4 uModel;
        uniform mat4 uLightViewProj;

        void main() {
            gl_Position = uLightViewProj * (uModel * vec4(aPos, 1.0));
        }
    """

    const val SHADOW_DEPTH_FRAGMENT = """#version 300 es
        precision mediump float;
        void main() {
            // Depth written automatically to GL_DEPTH_ATTACHMENT
        }
    """

    // =========================================================================
    // 3C. HDR BLOOM & ACES TONE-MAPPING COMPOSITE POST-PROCESSING SHADERS
    // =========================================================================
    const val POST_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aPos;
        out vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """

    const val BLOOM_BRIGHT_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;

        uniform sampler2D uSceneTex;
        uniform float uThreshold;
        uniform float uKnee;

        out vec4 fragColor;

        void main() {
            vec3 hdr = min(texture(uSceneTex, vUv).rgb, vec3(12.0));
            float brightness = dot(hdr, vec3(0.2126, 0.7152, 0.0722));
            float soft = clamp(brightness - uThreshold + uKnee, 0.0, 2.0 * uKnee);
            soft = (soft * soft) / (4.0 * uKnee + 0.0001);
            float contrib = max(brightness - uThreshold, soft) / max(brightness, 0.0001);
            fragColor = vec4(hdr * max(contrib, 0.0), 1.0);
        }
    """

    const val BLOOM_BLUR_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;

        uniform sampler2D uSourceTex;
        uniform vec2 uTexelStep;

        out vec4 fragColor;

        void main() {
            vec3 result = texture(uSourceTex, vUv).rgb * 0.227027;
            result += texture(uSourceTex, vUv + uTexelStep * 1.384615).rgb * 0.316216;
            result += texture(uSourceTex, vUv - uTexelStep * 1.384615).rgb * 0.316216;
            result += texture(uSourceTex, vUv + uTexelStep * 3.230769).rgb * 0.070270;
            result += texture(uSourceTex, vUv - uTexelStep * 3.230769).rgb * 0.070270;
            fragColor = vec4(result, 1.0);
        }
    """

    const val COMPOSITE_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;

        uniform sampler2D uSceneTex;
        uniform sampler2D uBloomTex;
        uniform float uBloomStrength;

        out vec4 fragColor;
$GLSL_TONEMAP_GAMMA
        void main() {
            vec3 hdr = texture(uSceneTex, vUv).rgb;
            vec3 bloom = texture(uBloomTex, vUv).rgb;
            vec3 color = hdr + bloom * uBloomStrength;
            color = toneMapAndGamma(color);
            fragColor = vec4(color, 1.0);
        }
    """

    // =========================================================================
    // 3D. GPU-INSTANCED WEATHER PARTICLE SHADER (RAIN, SNOW, ASH, SANDSTORM)
    // =========================================================================
    const val WEATHER_PARTICLE_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aCorner;
        layout(location = 1) in vec2 aUv;
        layout(location = 2) in vec4 aInstancePosScale;

        uniform mat4 uViewProj;
        uniform vec3 uCamRight;
        uniform vec3 uCamUp;
        uniform vec3 uParticleVel;
        uniform vec2 uParticleSize;

        out vec2 vUv;

        void main() {
            vec3 center = aInstancePosScale.xyz;
            float scale = aInstancePosScale.w;
            float speed = length(uParticleVel);

            // Align elongated precipitation streaks with velocity; otherwise billboard to camera
            vec3 axisY = (speed > 4.0) ? normalize(uParticleVel) : uCamUp;
            vec3 axisX = normalize(cross(axisY, cross(uCamRight, uCamUp)) + uCamRight * 0.001);

            vec3 worldPos = center
                + axisX * (aCorner.x * uParticleSize.x * scale)
                + axisY * (aCorner.y * uParticleSize.y * scale);
            vUv = aUv;
            gl_Position = uViewProj * vec4(worldPos, 1.0);
        }
    """

    const val WEATHER_PARTICLE_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec2 vUv;

        uniform vec3 uColor;
        uniform float uAlpha;

        out vec4 fragColor;

        void main() {
            vec2 p = vUv * 2.0 - 1.0;
            float r2 = dot(p, p);
            if (r2 > 1.0) discard;
            float soft = (1.0 - r2) * (1.0 - r2);
            fragColor = vec4(uColor, soft * uAlpha);
        }
    """

    // =========================================================================
    // 3E. BAKED STATIC SCENERY PBR SHADER (PER-VERTEX MATERIAL, SURFACE MAPS & 4-TAP PCF SHADOWS)
    // =========================================================================
    const val STATIC_ENTITY_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;
        layout(location = 3) in vec3 aAlbedo;
        layout(location = 4) in vec3 aEmissive;
        layout(location = 5) in vec3 aMaterial;

        uniform mat4 uViewProj;
        uniform mat4 uLightViewProj;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vUv;
        out vec3 vAlbedo;
        out vec3 vEmissive;
        out vec3 vMaterial;
        out vec4 vLightSpacePos;

        void main() {
            vec4 wp = vec4(aPos, 1.0);
            vWorldPos = aPos;
            vNormal = aNormal;
            vUv = aUv;
            vAlbedo = aAlbedo;
            vEmissive = aEmissive;
            vMaterial = aMaterial;
            vLightSpacePos = uLightViewProj * wp;
            gl_Position = uViewProj * wp;
        }
    """

    const val STATIC_ENTITY_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vUv;
        in vec3 vAlbedo;
        in vec3 vEmissive;
        in vec3 vMaterial;
        in vec4 vLightSpacePos;

        uniform sampler2D uArmorTex;
        uniform sampler2D uArmorSurfaceTex;
        uniform sampler2D uShadowMap;
        uniform float uShadowEnabled;
        uniform vec2 uShadowTexelSize;

        uniform vec3 uCameraPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;

        uniform int uNumLights;
        uniform vec4 uLightPosRad[8];
        uniform vec3 uLightCol[8];

        out vec4 fragColor;

        const float PI = 3.14159265;

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a = roughness * roughness;
            float a2 = a * a;
            float NdotH = max(dot(N, H), 0.0);
            float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
            return a2 / (PI * denom * denom + 0.0001);
        }

        float geometrySchlickGGX(float NdotV, float roughness) {
            float r = roughness + 1.0;
            float k = (r * r) / 8.0;
            return NdotV / (NdotV * (1.0 - k) + k + 0.0001);
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            float x = clamp(1.0 - cosTheta, 0.0, 1.0);
            float x2 = x * x;
            return F0 + (1.0 - F0) * (x2 * x2 * x);
        }

        vec3 srgbToLinear(vec3 c) {
            return c * (c * (c * 0.305306011 + 0.682171111) + 0.012522278);
        }

        float sampleShadowPCF(vec4 lightSpacePos, vec3 N, vec3 L) {
            if (uShadowEnabled < 0.5) return 1.0;
            vec3 proj = lightSpacePos.xyz / lightSpacePos.w * 0.5 + 0.5;
            if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) {
                return 1.0;
            }
            float cosTheta = max(dot(N, L), 0.0);
            float bias = max(0.0045 * (1.0 - cosTheta), 0.0012);
            float depth = proj.z - bias;
            float lit = 0.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2(-0.75, -0.25) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2( 0.75,  0.25) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2(-0.25,  0.75) * uShadowTexelSize).r) ? 0.0 : 1.0;
            lit += (depth > texture(uShadowMap, proj.xy + vec2( 0.25, -0.75) * uShadowTexelSize).r) ? 0.0 : 1.0;
            float edge = min(min(proj.x, 1.0 - proj.x), min(proj.y, 1.0 - proj.y));
            float fade = smoothstep(0.0, 0.08, edge);
            return mix(1.0, lit * 0.25, fade);
        }

        vec3 perturbNormalGrad(vec3 N, vec3 dp1, vec3 dp2, vec2 duv1, vec2 duv2, vec2 normalXY, float strength) {
            vec3 dp2perp = cross(dp2, N);
            vec3 dp1perp = cross(N, dp1);
            vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
            vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
            float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-6);
            vec2 nXY = normalXY * strength;
            float nZ = sqrt(max(1.0 - dot(nXY, nXY), 0.04));
            return normalize(T * (invmax * nXY.x) + B * (invmax * nXY.y) + N * nZ);
        }

        void main() {
            vec3 N = normalize(vNormal);
            vec3 Ngeom = N;
            vec3 V = normalize(uCameraPos - vWorldPos);

            vec2 uvScaled = vUv * 1.4;
            vec2 uvDdx = dFdx(uvScaled);
            vec2 uvDdy = dFdy(uvScaled);
            vec3 dp1 = dFdx(vWorldPos);
            vec3 dp2 = dFdy(vWorldPos);

            vec3 baseColor = vAlbedo;
            float metallic = clamp(vMaterial.x, 0.0, 1.0);
            float roughness = clamp(vMaterial.y, 0.12, 0.95);
            float texMix = vMaterial.z;
            if (texMix > 0.001) {
                vec3 texSample = srgbToLinear(textureGrad(uArmorTex, uvScaled, uvDdx, uvDdy).rgb);
                vec3 surfSample = textureGrad(uArmorSurfaceTex, uvScaled, uvDdx, uvDdy).rgb;
                baseColor = mix(vAlbedo, vAlbedo * (texSample * 2.15 + 0.18), texMix);
                vec2 normalXY = surfSample.rg * 2.0 - 1.0;
                N = perturbNormalGrad(Ngeom, dp1, dp2, uvDdx, uvDdy, normalXY, 0.55 * texMix);
                roughness = clamp(mix(roughness, roughness * (0.62 + surfSample.b * 0.76), texMix), 0.12, 0.95);
            }

            vec3 F0 = mix(vec3(0.04), baseColor, metallic);

            // Directional Sun PBR + 4-tap PCF shadow map
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float D = distributionGGX(N, H, roughness);
            float G = geometrySchlickGGX(NdotV, roughness) * geometrySchlickGGX(NdotL, roughness);
            vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

            vec3 spec = (D * G * F) / (4.0 * NdotV * NdotL + 0.001);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
            float shadow = sampleShadowPCF(vLightSpacePos, Ngeom, L);
            vec3 color = (kD * baseColor / PI + spec) * uSunColor * uSunIntensity * NdotL * shadow;

            // Hemisphere environment reflection + metallic sky bounce
            vec3 R = reflect(-V, N);
            vec3 envRefl = mix(uAmbientGround, uAmbientSky * 1.45, R.y * 0.5 + 0.5);
            vec3 hemi = mix(uAmbientGround, uAmbientSky, N.y * 0.5 + 0.5);
            vec3 fresnelEnv = fresnelSchlick(NdotV, F0);
            color += baseColor * (1.0 - metallic) * hemi + envRefl * fresnelEnv * (1.1 - roughness * 0.65);

            // Dynamic point lights
            for (int i = 0; i < 8; i++) {
                if (i >= uNumLights) break;
                vec3 lPos = uLightPosRad[i].xyz;
                float lRad = uLightPosRad[i].w;
                vec3 toL = lPos - vWorldPos;
                float dSq = dot(toL, toL);
                float rSq = lRad * lRad;
                if (dSq < rSq) {
                    float dist = sqrt(dSq);
                    vec3 lDir = toL / max(dist, 0.001);
                    float ndl = dot(N, lDir);
                    if (ndl > 0.0) {
                        float atten = 1.0 - (dist / lRad);
                        atten = atten * atten;
                        vec3 pH = normalize(V + lDir);
                        float pD = distributionGGX(N, pH, roughness);
                        vec3 pF = fresnelSchlick(max(dot(pH, V), 0.0), F0);
                        color += ((1.0 - metallic) * baseColor / PI + pD * pF * 0.35) * uLightCol[i] * ndl * atten * 2.8;
                    }
                }
            }

            color += vEmissive;

            float camDist = length(uCameraPos - vWorldPos);
            float fogFactor = 1.0 - exp(-camDist * uFogDensity * 0.78);
            color = mix(color, uFogColor, clamp(fogFactor, 0.0, 0.85));

            fragColor = vec4(color, 1.0);
        }
    """

    // =========================================================================
    // 4. GEODESIC FRESNEL ENERGY SHIELD DOME SHADER
    // =========================================================================
    val SHIELD_VERTEX =
        buildModelVertexShader(
            includeLocalDir = true,
            includeUv = false,
            normalizeNormal = true,
        )

    const val SHIELD_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vLocalDir;
        in vec3 vWorldPos;
        in vec3 vNormal;

        uniform vec3 uCameraPos;
        uniform vec3 uShieldColor;
        uniform float uShieldStrength;
        uniform float uTime;
        uniform int uNumRipples;
        uniform vec4 uRipples[4]; // xyz = dir, w = progress 0..1

        out vec4 fragColor;

        // Crisp procedural hexagonal / triangular geodesic wireframe lattice
        float geodesicGrid(vec3 p) {
            float lat = asin(clamp(p.y, -1.0, 1.0)) * 7.5;
            float lon = atan(p.z, p.x) * 8.5;
            float g1 = abs(fract(lat) - 0.5);
            float g2 = abs(fract(lon * 0.5 + lat * 0.5) - 0.5);
            float g3 = abs(fract(lon * 0.5 - lat * 0.5) - 0.5);
            float d = min(g1, min(g2, g3));
            return 1.0 - smoothstep(0.025, 0.075, d);
        }

        void main() {
            if (vLocalDir.y < -0.05) discard;

            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);
            float fresnel = pow(1.0 - abs(dot(N, V)), 2.2);

            float grid = geodesicGrid(vLocalDir);
            float scan = 0.5 + 0.5 * sin(vLocalDir.y * 18.0 - uTime * 3.4);

            // Multi-impact shockwave ripples on the energy dome
            float rippleGlow = 0.0;
            for (int i = 0; i < 4; i++) {
                if (i >= uNumRipples) break;
                vec4 r = uRipples[i];
                float ang = acos(clamp(dot(normalize(vLocalDir), normalize(r.xyz)), -1.0, 1.0));
                float wavePos = r.w * 2.2;
                float ring = exp(-pow((ang - wavePos) * 7.0, 2.0)) * (1.0 - r.w);
                rippleGlow += ring * 1.4;
            }

            float alpha = (0.08 + fresnel * 0.52 + grid * 0.34 + scan * 0.06 + rippleGlow * 0.55) * uShieldStrength;
            vec3 col = uShieldColor * (0.85 + grid * 0.9 + fresnel * 0.8 + rippleGlow * 1.6);
            col += vec3(0.45, 0.95, 1.0) * rippleGlow * 0.7;

            fragColor = vec4(col, clamp(alpha, 0.0, 0.88));
        }
    """

    // =========================================================================
    // 5. VOLUMETRIC EMISSIVE VFX SHADER (BLASTS, RINGS, BEAMS, TRAILS, RETICLES)
    // =========================================================================
    val VFX_VERTEX =
        buildModelVertexShader(
            includeLocalDir = false,
            includeUv = false,
            normalizeNormal = true,
        )

    const val VFX_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vNormal;
        in vec3 vWorldPos;

        uniform vec3 uCameraPos;
        uniform vec3 uColor;
        uniform float uAlpha;
        uniform float uCoreGlow;

        out vec4 fragColor;

        void main() {
            vec3 V = normalize(uCameraPos - vWorldPos);
            float ndv = abs(dot(normalize(vNormal), V));
            vec3 col = mix(uColor, vec3(1.0, 0.98, 0.88), pow(ndv, 2.5) * uCoreGlow);
            float a = uAlpha * (0.45 + 0.55 * ndv);
            fragColor = vec4(col, clamp(a, 0.0, 1.0));
        }
    """

    // =========================================================================
    // 5b. INSTANCED VOLUMETRIC VFX PARTICLE & AMBIENT DUST SHADER (ES 3.0)
    // =========================================================================
    const val VFX_INSTANCED_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;
        layout(location = 3) in vec3 aInstPos;
        layout(location = 4) in vec3 aInstScale;
        layout(location = 5) in vec3 aInstColor;
        layout(location = 6) in vec2 aInstAlphaGlow; // x = alpha, y = coreGlow

        uniform mat4 uViewProj;

        out vec3 vNormal;
        out vec3 vWorldPos;
        out vec3 vColor;
        out float vAlpha;
        out float vCoreGlow;

        void main() {
            vec3 safeScale = max(abs(aInstScale), vec3(0.0001));
            vec3 wp = aPos * aInstScale + aInstPos;
            vWorldPos = wp;
            vNormal = normalize(aNormal / safeScale);
            vColor = aInstColor;
            vAlpha = aInstAlphaGlow.x;
            vCoreGlow = aInstAlphaGlow.y;
            gl_Position = uViewProj * vec4(wp, 1.0);
        }
    """

    const val VFX_INSTANCED_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vNormal;
        in vec3 vWorldPos;
        in vec3 vColor;
        in float vAlpha;
        in float vCoreGlow;

        uniform vec3 uCameraPos;

        out vec4 fragColor;

        void main() {
            vec3 V = normalize(uCameraPos - vWorldPos);
            float ndv = abs(dot(normalize(vNormal), V));
            vec3 col = mix(vColor, vec3(1.0, 0.98, 0.88), pow(ndv, 2.5) * vCoreGlow);
            float a = vAlpha * (0.45 + 0.55 * ndv);
            fragColor = vec4(col, clamp(a, 0.0, 1.0));
        }
    """

    // =========================================================================
    // 5c. BATCHED CAMERA-FACING MISSILE PARABOLIC RIBBON SHADER (ES 3.0)
    // =========================================================================
    const val VFX_RIBBON_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aColor;
        layout(location = 2) in float aAlpha;
        layout(location = 3) in float aAcross;

        uniform mat4 uViewProj;

        out vec3 vColor;
        out float vAlpha;
        out float vAcross;

        void main() {
            vColor = aColor;
            vAlpha = aAlpha;
            vAcross = aAcross;
            gl_Position = uViewProj * vec4(aPos, 1.0);
        }
    """

    const val VFX_RIBBON_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vColor;
        in float vAlpha;
        in float vAcross;

        out vec4 fragColor;

        void main() {
            float ndv = sqrt(max(0.0, 1.0 - vAcross * vAcross));
            vec3 col = mix(vColor, vec3(1.0, 0.98, 0.88), pow(ndv, 2.5) * 0.9);
            float a = vAlpha * (0.45 + 0.55 * ndv);
            fragColor = vec4(col, clamp(a, 0.0, 1.0));
        }
    """

    // =========================================================================
    // 6. SOFT GROUND CONTACT SHADOW SHADER
    // =========================================================================
    const val SHADOW_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uModel;
        uniform mat4 uViewProj;

        out vec2 vUv;

        void main() {
            vUv = aUv;
            gl_Position = uViewProj * (uModel * vec4(aPos, 1.0));
        }
    """

    const val SHADOW_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec2 vUv;
        uniform float uOpacity;
        out vec4 fragColor;

        void main() {
            float d = length((vUv - vec2(0.5)) * 2.0);
            float alpha = (1.0 - smoothstep(0.15, 1.0, d)) * uOpacity;
            if (alpha < 0.01) discard;
            fragColor = vec4(0.03, 0.02, 0.02, alpha);
        }
    """

    // =========================================================================
    // 6B. BAKED STATIC CONTACT SHADOW SHADER (PER-VERTEX WORLD POS & OPACITY)
    // =========================================================================
    const val STATIC_SHADOW_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec2 aUv;
        layout(location = 2) in float aOpacity;

        uniform mat4 uViewProj;

        out vec2 vUv;
        out float vOpacity;

        void main() {
            vUv = aUv;
            vOpacity = aOpacity;
            gl_Position = uViewProj * vec4(aPos, 1.0);
        }
    """

    const val STATIC_SHADOW_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec2 vUv;
        in float vOpacity;
        out vec4 fragColor;

        void main() {
            float d = length((vUv - vec2(0.5)) * 2.0);
            float alpha = (1.0 - smoothstep(0.15, 1.0, d)) * vOpacity;
            if (alpha < 0.01) discard;
            fragColor = vec4(0.03, 0.02, 0.02, alpha);
        }
    """

    fun createProgram(
        vertexSrc: String,
        fragmentSrc: String,
    ): Int {
        var vs = 0
        var fs = 0
        try {
            vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
            if (vs == 0) return 0
            fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
            if (fs == 0) return 0
            val prog = GLES30.glCreateProgram()
            if (prog == 0) {
                Log.e(TAG, "Failed to create shader program")
                return 0
            }
            GLES30.glAttachShader(prog, vs)
            GLES30.glAttachShader(prog, fs)
            GLES30.glLinkProgram(prog)
            val status = IntArray(1)
            GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES30.glGetProgramInfoLog(prog)
                Log.e(TAG, "Shader link error: $log")
                GLES30.glDeleteProgram(prog)
                return 0
            }
            return prog
        } finally {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
        }
    }

    private fun compileShader(
        type: Int,
        src: String,
    ): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            Log.e(TAG, "Failed to create shader ($type)")
            return 0
        }
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            Log.e(TAG, "Shader compile error ($type): $log")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
