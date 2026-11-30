# xMemory Stage II: entropy 기반 Episode 추가

- 상태: HOLD — 임베딩 모델에 더해 entropy용 생성 모델까지 노트북에 올리는 부담 때문에 보류(2026-11-21)
- 우선순위: P2
- 선행 작업: [Component 검색](../../../feature/memory-xmemory/src/main/kotlin/com/homeassistant/feature/memory/xmemory/usecase/component/README.md#component-검색)
- 근거: [xMemory v4](https://arxiv.org/html/2602.02007v4) §3.3, Algorithm 1, Appendix A.3·B

## 문제

xMemory Stage II(식 5)는 Stage I에서 고른 Component에 연결된 Episode를 차례로 보고, reader의 다음 토큰 entropy가
줄 때만(ΔU(s|C,q) = U(C,q) − U(C∪{s},q) > 0) context에 더한다. 넣은 Episode의 source record도 같은 규칙으로 하나씩 더한다.
더 줄일 후보가 없으면 끝난다.

지금은 Stage I(`ComponentSearcher`, 식 4)만 논문대로다. Episode는 `EpisodeSearcher`가 질문과 cosine 가까운 10개를
따로 검색하고, 전부 context에 싣는다. source record는 싣지 않는다.

## 제약

- 대화 reader(Claude, Codex CLI)는 logit을 주지 않는다. 논문도 그런 reader(GPT-5 nano)에는 logit을 주는 다른 모델
  (GPT-4.1-mini, §4.1)로 entropy를 재고 답은 원래 reader가 쓴다. open reader(Qwen3-8B)는 자기 logit을 쓴다.
- proxy 후보는 이미 쓰는 Ollama다. 지금은 임베딩 모델만 띄우므로 생성 모델을 추가로 받아야 한다.
- 질문당 proxy 호출 = 1 + 후보 Episode 수 + 넣은 Episode의 source record 수. Component 5개, Episode당 record 5개면 최대 약 31회다.
- proxy의 entropy가 실제 reader의 불확실성을 대신한다는 보장은 없다.
- 논문이 정하지 않은 것: 후보 Episode 정렬 기준("ranked order"만 있음), entropy를 재는 token 위치와 vocab 범위,
  token 예산 B 값.

## 설계안

빠진 Stage II만 더한다. 스키마 변경은 없다(`Episode.evidenceRefs`가 이미 source record id).

- `XMemoryContextProvider`가 Stage I → Stage II를 orchestration하고 Components / Episodes / Source records 섹션을 낸다.
- 새 use case `ExpandContextByUncertainty`: coarse context C = 고른 Component의 statement. 후보 Episode는 고른 Component의
  출처 Episode를 Component를 고른 순서로 본다. ΔU > 0이면 넣고, 그 Episode의 source record를 같은 규칙으로 판정한다.
- 새 outbound port `AnswerUncertainty`: U(C,q). Ollama adapter는 `/api/chat`에 `logprobs=true, top_logprobs=20,
  num_predict=1, temperature=0`으로 첫 답 token 분포를 받아 정규화한 top 20으로 −Σp·ln p를 계산한다.
- 새 outbound query: 사용자가 읽을 수 있는 source record를 id로 조회한다. 접근 필터는 SQL에서 한다.

```mermaid
sequenceDiagram
    participant Chat as ContextAssembler
    participant Provider as XMemoryContextProvider
    participant StageI as ComponentSearcher
    participant StageII as ExpandContextByUncertainty
    participant Proxy as AnswerUncertainty
    participant Records as SourceRecordRepository
    Chat->>Provider: sections(userId, question)
    Provider->>StageI: search(userId, question)
    StageI-->>Provider: backbone Component (pick 순서)
    Provider->>StageII: expand(userId, question, Components)
    StageII->>Proxy: U(C, q)
    loop 출처 Episode마다 (pick 순서)
        StageII->>Proxy: U(C ∪ {episode}, q)
        alt ΔU > 0
            StageII->>Records: findVisibleTo(userId, evidenceRefs)
            loop source record마다
                StageII->>Proxy: U(C ∪ {record}, q)
            end
        end
    end
    StageII-->>Provider: 넣은 Episode, source record
    Provider-->>Chat: Components, Episodes, Source records
```

## 재개할 때 정할 것

- Stage I 개수 제한: 논문은 후보가 다 떨어질 때까지 고른다. 지금의 Group 3개·Component 5개 제한을 둘지 정한다.
- `EpisodeSearcher`: Component는 장기 지식만 담아 일회성 사건 Episode는 Component 경로로 찾지 못한다.
  가까운 Episode를 Stage II 후보 뒤에 붙여 같은 ΔU 규칙으로 판정할지, 논문대로 뺄지 정한다.
- proxy 생성 모델: 한국어가 되는 모델 하나를 정하고 질문당 지연을 잰다.

## 시작 조건

- proxy 생성 모델을 돌릴 자원이 있다.
- 같은 질문 묶음에서 현재 방식과 답변 품질을 비교해 효과가 있을 때 도입한다.
