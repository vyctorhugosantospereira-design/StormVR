// lens.h - distorcao de lente estilo Cardboard (a MESMA conta no driver, no celular e nos testes).
// Antes ela so existia dentro do HmdDevice::ComputeDistortion. Agora fica aqui para:
//  - o driver usar quando a lente e feita no PC (modo antigo);
//  - os testes conferirem que o shader do celular (lente + reprojecao no celular) da exatamente o mesmo resultado.
// Java equivalente: app/src/main/java/com/stormvr/app/core/Timewarp.java (lensSample).
#pragma once

namespace lens {

// (u,v) = ponto no painel de UM olho (0..1, v para baixo). Devolve onde amostrar a imagem renderizada desse olho (0..1).
// sep = deslocamento do centro (fracao da largura do olho; + afasta as imagens), k1/k2 = distorcao radial,
// aspect = largura/altura do olho. chroma = escala extra deste canal de cor (0 = verde; ~-0.01 vermelho, ~+0.01 azul).
inline void Distort(bool leftEye, float u0, float v, float sep, float k1, float k2, float aspect, float chroma, float& su, float& sv) {
    const float u = u0 + (leftEye ? sep : -sep);
    const float px = (u - 0.5f) * 2.f * aspect, py = (v - 0.5f) * 2.f;      // unidades de meia-altura
    const float r2 = px * px + py * py;
    const float sc = (1.f + k1 * r2 + k2 * r2 * r2) * (1.f + chroma);
    su = 0.5f + (u - 0.5f) * sc;
    sv = 0.5f + (v - 0.5f) * sc;
}

}  // namespace lens
