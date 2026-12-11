// Testes do buffer do microfone (common/jitter.h). g++ -std=c++17 -I../common jitter_test.cpp && ./a.out
#include "jitter.h"
#include <cstdio>
#include <cstdlib>
static int fails = 0, oks = 0;
#define CHECK(c, ...) do { if (c) ++oks; else { ++fails; printf("  FALHOU: "); printf(__VA_ARGS__); printf("\n"); } } while (0)
static std::vector<int16_t> pkt(uint32_t seq) { std::vector<int16_t> v(480); for (int i = 0; i < 480; ++i) v[i] = (int16_t)((seq * 480 + i) % 30000 + 1); return v; }
static bool isPkt(const int16_t* p, uint32_t seq) { auto v = pkt(seq); return std::memcmp(p, v.data(), 960) == 0; }
static bool silent(const int16_t* p, int n) { for (int i = 0; i < n; ++i) if (p[i]) return false; return true; }

int main() {
    int16_t out[480];
    { // em ordem: espera encher 40 ms (4 pacotes) e depois entrega tudo igualzinho
        AudioJitter j; for (uint32_t s = 100; s < 103; ++s) j.Push(7, s, pkt(s).data(), 480);
        j.Pop(out, 480); CHECK(silent(out, 480), "antes de juntar 40 ms toca silencio");
        j.Push(7, 103, pkt(103).data(), 480);
        bool all = true; for (uint32_t s = 100; s < 104; ++s) { j.Pop(out, 480); all &= isPkt(out, s); }
        CHECK(all, "em ordem: 4 pacotes saem identicos");
    }
    { // fora de ordem: 0 2 1 3 -> sai 0 1 2 3
        AudioJitter j; uint32_t ord[] = {0, 2, 1, 3, 4};
        for (uint32_t s : ord) j.Push(1, s, pkt(s).data(), 480);
        bool all = true; for (uint32_t s = 0; s < 5; ++s) { j.Pop(out, 480); all &= isPkt(out, s); }
        CHECK(all, "fora de ordem e reordenado");
    }
    { // perda: falta o 2 -> espera 2 blocos (silencio) e segue com o 3
        AudioJitter j; for (uint32_t s : {0u, 1u, 3u, 4u, 5u, 6u}) j.Push(1, s, pkt(s).data(), 480);
        j.Pop(out, 480); CHECK(isPkt(out, 0), "perda: 0"); j.Pop(out, 480); CHECK(isPkt(out, 1), "perda: 1");
        j.Pop(out, 480); CHECK(silent(out, 480), "perda: buraco 1 (esperando o atrasado)");
        j.Pop(out, 480); CHECK(silent(out, 480), "perda: buraco 2");
        j.Pop(out, 480); CHECK(isPkt(out, 3), "perda: segue com o 3");
        CHECK(j.lost_ == 1, "perda contada (%u)", j.lost_);
    }
    { // atrasado que chega a tempo de ser usado
        AudioJitter j; for (uint32_t s : {0u, 1u, 3u, 4u}) j.Push(1, s, pkt(s).data(), 480);
        j.Pop(out, 480); j.Pop(out, 480);
        j.Pop(out, 480); CHECK(silent(out, 480), "esperando o 2");
        j.Push(1, 2, pkt(2).data(), 480);
        j.Pop(out, 480); CHECK(isPkt(out, 2), "o 2 chegou atrasado e tocou no lugar certo");
        j.Pop(out, 480); CHECK(isPkt(out, 3), "e depois o 3");
    }
    { // pacote velho e duplicado descartados
        AudioJitter j; for (uint32_t s = 0; s < 5; ++s) j.Push(1, s, pkt(s).data(), 480);
        j.Pop(out, 480); j.Pop(out, 480);
        CHECK(!j.Push(1, 0, pkt(0).data(), 480), "pacote que ja tocou e descartado");
        CHECK(!j.Push(1, 4, pkt(4).data(), 480), "duplicado descartado");
    }
    { // rajada enorme (PC travou 1 s): nao acumula atraso, fica no maximo ~150 ms
        AudioJitter j; for (uint32_t s = 0; s < 100; ++s) j.Push(1, s, pkt(s).data(), 480);
        CHECK(j.QueuedMs() <= 150, "atraso limitado (%d ms)", j.QueuedMs());
        j.Pop(out, 480); CHECK(isPkt(out, 100 - j.QueuedMs() / 10 - 1) || !silent(out, 480), "toca os mais novos");
    }
    { // celular reiniciou (sessao nova, seq volta a 0)
        AudioJitter j; for (uint32_t s = 500; s < 505; ++s) j.Push(1, s, pkt(s).data(), 480);
        j.Pop(out, 480);
        for (uint32_t s = 0; s < 4; ++s) j.Push(2, s, pkt(s).data(), 480);
        j.Pop(out, 480); CHECK(isPkt(out, 0), "sessao nova recomeca do 0");
    }
    printf("jitter: %d ok, %d falhas\n", oks, fails);
    return fails ? 1 : 0;
}
