// Sums for fit.py, and the fitted filter itself for quick scores. Columns -3..2, rows -1..1 around the pixel, luma 0..1.
// gcc -O3 -march=native -ffast-math -fopenmp -shared -fPIC fit.c -o /tmp/fit.so -lm
#include <math.h>
enum { C = 6, R = 3, D = 18, G = 5, CELL = 72 };
static const float K[4] = {-.0234375f, .2265625f, .8671875f, -.0703125f};
static inline float at(const float *y, int h, int w, int r, int c) { return y[(r < 0 ? 0 : r >= h ? h - 1 : r) * w + (c < 0 ? 0 : c >= w ? w - 1 : c)]; }
// the pixel's surroundings, its plain Catmull-Rom value, the energy, and where it lies on the 5 x 5 map (four nodes, blended)
static int place(const float *y, int h, int w, int r, int c, int side, const float *step, float *P, float *plain, int *node, float *wt) {
  for (int j = 0; j < R; j++) for (int i = 0; i < C; i++) P[j * C + i] = at(y, h, w, r + j - 1, c + (side ? 3 - i : i - 3));
  const float *m = P + C; *plain = K[0] * m[1] + K[1] * m[2] + K[2] * m[3] + K[3] * m[4]; float xx = 0, yy = 0, xy = 0;
  for (int i = 2; i <= 3; i++) { float a = (m[i + 1] - m[i - 1]) * .25f, b = (P[2 * C + i] - P[i]) * .5f, s = (i - 1) / 3.f; xx += s * a * a; yy += s * b * b; xy += s * a * b; }
  float e = xx + yy; if (e < step[0]) return 0; int k = (e >= step[1]) + (e >= step[2]) + (e >= step[3]);
  float u = (xx - yy) / e * 2 + 2, v = 2 * xy / e * 2 + 2; int a = u < 0 ? 0 : u >= 4 ? 3 : (int)u, b = v < 0 ? 0 : v >= 4 ? 3 : (int)v; u -= a; v -= b;
  node[0] = (k * G + b) * G + a; node[1] = node[0] + 1; node[2] = node[0] + G; node[3] = node[2] + 1;
  wt[0] = (1 - u) * (1 - v); wt[1] = u * (1 - v); wt[2] = (1 - u) * v; wt[3] = u * v; return 1; }
void sums(const float *y, const float *ref, int h, int w, const float *step, int every, double *A, double *B, double *N, double *A1, double *B1) {
  for (int r = 0; r < h; r++) for (int c = (r * 7) % every; c < w; c += every) for (int side = 0; side < 2; side++) {
    float P[D], X[D], plain, wt[4], F[CELL]; int node[4], on = place(y, h, w, r, c, side, step, P, &plain, node, wt); float t = ref[r * 2 * w + 2 * c + side] - plain;
    for (int i = 0; i < D; i++) X[i] = P[i] - plain;
    for (int i = 0; i < D; i++) { for (int j = 0; j < D; j++) A1[i * D + j] += X[i] * X[j]; B1[i] += X[i] * t; }
    if (!on) continue;
    for (int n = 0; n < 4; n++) for (int i = 0; i < D; i++) F[n * D + i] = wt[n] * X[i];
    double *a = A + (long)node[0] * CELL * CELL, *b = B + (long)node[0] * CELL; N[node[0]]++;
    for (int i = 0; i < CELL; i++) { for (int j = 0; j < CELL; j++) a[i * CELL + j] += F[i] * F[j]; b[i] += F[i] * t; } } }
void rebuild(const float *y, int h, int w, const float *step, const float *W, float *out) {
#pragma omp parallel for
  for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) for (int side = 0; side < 2; side++) {
    float P[D], plain, wt[4]; int node[4]; int on = place(y, h, w, r, c, side, step, P, &plain, node, wt); float v = plain, lo = 1, hi = 0;
    if (on) for (int n = 0; n < 4; n++) { const float *f = W + node[n] * D; float s = 0; for (int i = 0; i < D; i++) s += f[i] * (P[i] - plain); v += wt[n] * s; }
    for (int j = 0; j < R; j++) for (int i = 2; i <= 3; i++) { float x = P[j * C + i]; lo = x < lo ? x : lo; hi = x > hi ? x : hi; }
    float s = .15f * (hi - lo); v = v < lo - s ? lo - s : v > hi + s ? hi + s : v; out[r * 2 * w + 2 * c + side] = v < 0 ? 0 : v > 1 ? 1 : v; } }
