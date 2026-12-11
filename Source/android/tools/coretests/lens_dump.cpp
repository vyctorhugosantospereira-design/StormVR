// Mesma grade do TimewarpTest.dumpLens, mas com o lens.h do driver: as duas saidas tem que bater.
#include <cstdio>
#include "../../../pc_driver/common/lens.h"
int main() {
    for (int e = 0; e < 2; ++e) for (float u = 0; u <= 1.0001f; u += 0.125f) for (float v = 0; v <= 1.0001f; v += 0.125f) {
        float su, sv; lens::Distort(e == 0, u, v, 0.02f, 0.34f, 0.55f, 0.9f, 0.01f, su, sv);
        printf("%d,%.4f,%.4f,%.7f,%.7f\n", e, u, v, su, sv);
    }
}
