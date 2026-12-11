// jitter.h - buffer de audio do microfone do celular (Wi-Fi entrega pacotes em rajadas, fora de ordem ou perdidos).
// Guarda os pacotes pelo numero de sequencia e entrega um fluxo continuo: pacote perdido vira silencio curto,
// atraso acumulado e descartado (a voz nao fica cada vez mais atrasada). Portavel (testado no Linux, usado no Windows).
#pragma once
#include <cstdint>
#include <algorithm>
#include <cstring>
#include <map>
#include <vector>

class AudioJitter {
public:
    // targetMs: atraso alvo (folga contra rajadas). maxMs: acima disso descarta o excesso.
    AudioJitter(int sampleRate = 48000, int targetMs = 40, int maxMs = 150) : rate_(sampleRate), target_(sampleRate * targetMs / 1000), max_(sampleRate * maxMs / 1000) {}

    // Chega um pacote (session/seq do KbtAudioHeader). Devolve false se foi descartado (velho/duplicado).
    bool Push(uint32_t session, uint32_t seq, const int16_t* pcm, int n) {
        if (n <= 0) return false;
        if (!haveSession_ || session != session_) { Reset(); haveSession_ = true; session_ = session; next_ = seq; }
        if ((int32_t)(seq - next_) < 0) { ++late_; return false; }                         // ja passou da hora de tocar
        if (pending_.count(seq)) { ++dup_; return false; }
        pending_[seq].assign(pcm, pcm + n);
        queued_ += n;
        // atraso grande demais (ex.: o PC travou): pula para perto do alvo descartando o mais velho
        while (queued_ > max_ && !pending_.empty()) {
            auto it = pending_.find(next_);
            if (it == pending_.end()) it = pending_.begin();
            queued_ -= (int)it->second.size(); next_ = it->first + 1; pending_.erase(it); ++dropped_;
        }
        if (!started_ && queued_ >= target_) started_ = true;
        return true;
    }

    // Preenche 'out' com n amostras (silencio onde nao ha audio). Chamado pelo tocador a cada bloco.
    void Pop(int16_t* out, int n) {
        int w = 0;
        if (started_) {
            while (w < n) {
                if (cur_.empty() || curPos_ >= (int)cur_.size()) {
                    if (pending_.empty()) { started_ = false; ++underruns_; break; }          // acabou: espera encher de novo
                    auto it = pending_.find(next_);
                    if (it == pending_.end()) {
                        // pacote 'next_' perdido: se ja ha pacotes depois dele, pula (vira um buraco curto de silencio)
                        it = pending_.begin();
                        const uint32_t gap = it->first - next_;
                        if (gap > 0 && missWait_ < 2) { ++missWait_; break; }                   // espera 2 blocos pelo atrasado
                        lost_ += gap;
                    }
                    missWait_ = 0;
                    cur_.swap(it->second); curPos_ = 0; queued_ -= (int)cur_.size();
                    next_ = it->first + 1; pending_.erase(it);
                }
                const int k = (std::min)(n - w, (int)cur_.size() - curPos_);   // (std::min): o windows.h define uma macro min
                std::memcpy(out + w, cur_.data() + curPos_, k * sizeof(int16_t));
                w += k; curPos_ += k;
            }
        }
        if (w < n) std::memset(out + w, 0, (n - w) * sizeof(int16_t));
    }

    void Reset() { pending_.clear(); cur_.clear(); curPos_ = 0; queued_ = 0; started_ = false; missWait_ = 0; }
    int QueuedMs() const { return (queued_ + (int)cur_.size() - curPos_) * 1000 / rate_; }
    uint32_t lost_ = 0, late_ = 0, dup_ = 0, dropped_ = 0, underruns_ = 0;

private:
    int rate_, target_, max_;
    bool haveSession_ = false, started_ = false;
    uint32_t session_ = 0, next_ = 0;
    int queued_ = 0, missWait_ = 0;
    std::map<uint32_t, std::vector<int16_t>> pending_;
    std::vector<int16_t> cur_;
    int curPos_ = 0;
};
