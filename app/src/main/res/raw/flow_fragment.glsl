#version 300 es
precision highp float;
out vec4 pixel;
uniform vec2 size, pointer;
uniform sampler2D artwork;
uniform float time, energy;
uniform vec3 bands;
uniform int waveCount;
uniform vec4 waves[4];

void main() {
    vec2 uv = gl_FragCoord.xy / size;
    vec2 aspect = size / min(size.x, size.y);
    vec2 p = (uv - .5) * aspect;
    for (int i = 0; i < waveCount; ++i) {
        vec2 d = (uv - waves[i].xy) * aspect;
        float age = waves[i].z;
        float force = (1.0 - smoothstep(.0, 1.2, age)) * exp(-dot(d,d) * 14.);
        p += vec2(-d.y, d.x) * force * 1.65;
    }
    p += pointer * .46;
    float t = time + energy * .45;
    p += (.19 + .12 * bands.x) * sin(p.yx * 3. + vec2(t, -t));
    p += (.09 + .06 * bands.y) * cos(p.yx * 6. + vec2(-t, t));
    p += .035 * sin(p.yx * 13. + t);
    float fold = sin(p.x * 5. + p.y * 3. + t);
    vec2 sampleUV = .5 + .46 * sin(p * 2.7 + fold);
    float lod = max(0., log2(float(textureSize(artwork, 0).x)) - 3.);
    vec3 ink = textureLod(artwork, sampleUV, lod).rgb;
    vec3 sheen = mix(vec3(.31,.72,.96), vec3(.85,.56,.92), .5 + .5 * fold);
    vec3 color = ink * .79 + sheen * (.18 + .15 * fold);
    float rim = 1. - abs(fold);
    color += vec3(.67,.88,1.) * rim * rim * (.24 + .13 * energy);
    color += .07 * bands.z * cos(p.x * 45. + p.y * 32. + t);
    pixel = vec4(color * (.42 + .58 * smoothstep(.0, .32, uv.y)), 1.);
}
