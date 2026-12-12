// KDE edge bundling kernels (KDEEB, Hurter, Ersoy & Telea 2012, GPU formulation after
// van der Zwan, Codreanu & Telea, CUBu 2016). Mirrors JavaKdeBackend / PolylineOps.
// Points are float2, S samples per edge; sample 0 and S-1 are fixed node positions.
// Density is accumulated in fixed point (int atomics are core in OpenCL 1.1).

__kernel void ClearGrid(__global int* grid, int n)
{
    int i = get_global_id(0);
    if (i < n)
        grid[i] = 0;
}

__kernel void Splat(__global const float2* pts, int nPts, int S,
                    __global int* grid, int W, int H,
                    float ox, float oy, float invCell, float scale)
{
    int i = get_global_id(0);
    if (i >= nPts)
        return;
    int k = i % S;
    float2 p = pts[i];
    float w = 0.0f;
    if (k > 0)
        w += distance(p, pts[i - 1]);
    if (k < S - 1)
        w += distance(p, pts[i + 1]);
    w *= 0.5f * invCell * scale;

    float u = (p.x - ox) * invCell;
    float v = (p.y - oy) * invCell;
    int i0 = (int)floor(u);
    int j0 = (int)floor(v);
    if (i0 < 0 || j0 < 0 || i0 >= W - 1 || j0 >= H - 1)
        return;
    float fx = u - i0, fy = v - j0;
    int idx = j0 * W + i0;
    atomic_add(&grid[idx],         (int)(w * (1.0f - fx) * (1.0f - fy) + 0.5f));
    atomic_add(&grid[idx + 1],     (int)(w * fx * (1.0f - fy) + 0.5f));
    atomic_add(&grid[idx + W],     (int)(w * (1.0f - fx) * fy + 0.5f));
    atomic_add(&grid[idx + W + 1], (int)(w * fx * fy + 0.5f));
}

// Horizontal pass; converts fixed point to float.
__kernel void BlurX(__global const int* in, __global float* out, int W, int H,
                    __global const float* wts, int R, float invScale)
{
    int id = get_global_id(0);
    if (id >= W * H)
        return;
    int x = id % W;
    int row = id - x;
    int lo = max(-R, -x), hi = min(R, W - 1 - x);
    float s = 0.0f;
    for (int d = lo; d <= hi; d++)
        s += wts[d + R] * (float)in[row + x + d];
    out[id] = s * invScale;
}

__kernel void BlurY(__global const float* in, __global float* out, int W, int H,
                    __global const float* wts, int R)
{
    int id = get_global_id(0);
    if (id >= W * H)
        return;
    int x = id % W;
    int y = id / W;
    int lo = max(-R, -y), hi = min(R, H - 1 - y);
    float s = 0.0f;
    for (int d = lo; d <= hi; d++)
        s += wts[d + R] * in[(y + d) * W + x];
    out[id] = s;
}

static float sampleGrid(__global const float* f, int W, int H, float u, float v)
{
    int i0 = (int)floor(u);
    int j0 = (int)floor(v);
    if (i0 < 0 || j0 < 0 || i0 >= W - 1 || j0 >= H - 1)
        return 0.0f;
    float fx = u - i0, fy = v - j0;
    int idx = j0 * W + i0;
    return (1.0f - fx) * (1.0f - fy) * f[idx] + fx * (1.0f - fy) * f[idx + 1]
         + (1.0f - fx) * fy * f[idx + W] + fx * fy * f[idx + W + 1];
}

__kernel void Advect(__global float2* pts, int nPts, int S,
                     __global const float* dens, int W, int H,
                     float ox, float oy, float invCell, float step)
{
    int i = get_global_id(0);
    if (i >= nPts)
        return;
    int k = i % S;
    if (k == 0 || k == S - 1)
        return;
    float2 p = pts[i];
    float u = (p.x - ox) * invCell;
    float v = (p.y - oy) * invCell;
    float gx = sampleGrid(dens, W, H, u + 1.0f, v) - sampleGrid(dens, W, H, u - 1.0f, v);
    float gy = sampleGrid(dens, W, H, u, v + 1.0f) - sampleGrid(dens, W, H, u, v - 1.0f);
    float len = sqrt(gx * gx + gy * gy);
    if (len > 1e-12f)
        pts[i] = p + (float2)(gx, gy) * (step / len);
}

__kernel void Smooth(__global const float2* in, __global float2* out, int nPts, int S, float alpha)
{
    int i = get_global_id(0);
    if (i >= nPts)
        return;
    int k = i % S;
    if (k == 0 || k == S - 1)
        out[i] = in[i];
    else
        out[i] = (1.0f - alpha) * in[i] + alpha * 0.5f * (in[i - 1] + in[i + 1]);
}

// One work item per edge: resample S points to S points uniformly spaced in arc length.
__kernel void Resample(__global const float2* in, __global float2* out, int nEdges, int S)
{
    int e = get_global_id(0);
    if (e >= nEdges)
        return;
    int base = e * S;
    float total = 0.0f;
    for (int k = 1; k < S; k++)
        total += distance(in[base + k], in[base + k - 1]);
    if (total <= 0.0f) {
        for (int j = 0; j < S; j++)
            out[base + j] = in[base];
        return;
    }
    int seg = 0;
    float segStart = 0.0f;
    float segLen = distance(in[base + 1], in[base]);
    for (int j = 0; j < S; j++) {
        float target = total * (float)j / (float)(S - 1);
        while (seg < S - 2 && segStart + segLen < target) {
            segStart += segLen;
            seg++;
            segLen = distance(in[base + seg + 1], in[base + seg]);
        }
        float t = segLen > 0.0f ? clamp((target - segStart) / segLen, 0.0f, 1.0f) : 0.0f;
        out[base + j] = mix(in[base + seg], in[base + seg + 1], t);
    }
    out[base] = in[base];
    out[base + S - 1] = in[base + S - 1];
}
