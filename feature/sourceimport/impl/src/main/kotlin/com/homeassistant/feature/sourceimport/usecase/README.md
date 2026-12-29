# Source import use case

`SourceImportService`는 입력 source record와 PDF·이미지 reference 원본을 저장하고 주입 job 하나를
`SourceImportJobQueue`에 넣은 뒤 job id를 돌려준다. `AnalyzeSubmittedSourcesService`가 job을 하나씩 꺼내
reference를 해석해 source record로 저장하고, job이 다루는 record 수를 기록한다. 저장된 record에서 episode를
추출하는 일은 memory update(`XMemoryUpdateService`)의 첫 단계가 `EpisodeExtractionQueue`로 맡는다. source record에는
제출한 사용자(`submittedBy`)가 함께 저장되고, 추출된 episode의 작성자가 된다. 파일과 카카오톡 가져오기에는 별도의 preview/review 단계가 없다.
`KnowledgeProposalsService`는 채팅 agent가 제안한 내용을 보관하고, 사용자가 저장을 누른 것만 `SourceImportService`로 넘긴다.
`HouseholdImportBacklogService`는 가족 ADMIN에게 구성원들의 주입 현황을 보여 준다.

추출 계약은 독립적인 `content`와 `evidenceIds`만 갖는다. 모델 응답의 `text`와
`evidenceRecordIds`를 이 계약으로 변환하며, 고정된 정보 종류·대상 필드·확실성 enum을 요구하지
않는다. 보낸 사람과 시각은 근거 source record에 남는다.
모델 입력에는 메시지 시각을 넣지 않는다. 분야별 분류로 수집 범위를 제한하지 않는다.
권한은 추출 모델이 판단하지 않고 근거 source의 immutable access에서 결정한다.

HTTP adapter가 인증된 principal의 application userId, source, access를 `SourceImport.submit`에 직접 전달하고,
같은 사용자가 `SourceImport.findRecentJobs`로 자신이 최근 제출한 job 10건의 source 이름·상태·record 수·마지막 오류·시각을 조회한다.
다른 사용자의 job은 보이지 않는다.
`AnalyzeSubmittedSources.analyzeReadyJobs`는 준비된 job이 없을 때까지 job을 하나씩 차례로 분석하므로 두 job이 동시에
처리되지 않는다. scheduler adapter의 `SourceImportWorker`는 한 스레드에서 이것을 10초 간격으로 한 번씩 호출하고 결과를 기록한다.
채널 identity 해석과 등록 대기 workflow는 없다.

## 접수

```mermaid
sequenceDiagram
    actor Caller
    participant Import as SourceImportService
    participant Access as UserAccessPolicy
    participant Household as HouseholdMembers
    participant Sources as SourceRecordRepository
    participant Jobs as SourceImportJobQueue

    Caller->>Import: submit(request)
    Import->>Access: request.userId 인가
    Import->>Household: findMembersOf(request.userId)
    Note over Import: restricted audience는 제출자 가구 구성원이어야 한다
    Import->>Sources: save(source, records, submittedBy, access)
    alt 동일 record가 다른 열람 범위로 저장됨
        Sources-->>Import: AccessConflict(existingAccess)
        Import-->>Caller: SourceAccessConflictException(existingAccess)
    else 저장 성공
        Sources-->>Import: Saved(newRecords, alreadyStoredRecords)
        alt 새 record와 reference가 모두 없음
            Import-->>Caller: DuplicateSourceRecordsException
        else 새로 저장할 것이 있음
            opt PDF 또는 이미지 reference
                Import->>Sources: saveReference(reference)
            end
            Import->>Jobs: enqueue(submission)
            Import-->>Caller: SourceImportSubmissionResult(jobId)
        end
    end
```

## 채팅 제안

```mermaid
sequenceDiagram
    actor User
    participant Agent as 채팅 agent
    participant Proposals as KnowledgeProposalsService
    participant Repository as KnowledgeProposalRepository
    participant Import as SourceImportService

    Agent->>Proposals: propose(userId, title, statement)
    Proposals->>Repository: save(owner, proposal)
    User->>Proposals: findWaiting(userId)
    Proposals-->>User: 기다리는 제안
    alt 저장
        User->>Proposals: accept(userId, id, access)
        Note over Proposals,Import: 한 UnitOfWork
        Proposals->>Import: submit(request)
        Proposals->>Repository: deleteByOwnerAndId(owner, id)
    else 저장 안 함
        User->>Proposals: dismiss(userId, id)
        Proposals->>Repository: deleteByOwnerAndId(owner, id)
    end
```

## 주입 round

```mermaid
sequenceDiagram
    participant Worker as SourceImportWorker
    participant Round as AnalyzeSubmittedSourcesService
    participant Jobs as SourceImportJobQueue
    participant Sources as SourceRecordRepository
    participant Reference as SourceReferenceInterpreter

    Worker->>Round: analyzeReadyJobs()
    loop 준비된 job이 있는 동안
        Round->>Jobs: claimNext(now, retryBefore, staleProcessingBefore, maxAttempts)
        opt job에 reference가 있음
            Round->>Sources: findReferenceContent(referenceId)
            Round->>Reference: interpret(reference)
            Reference-->>Round: 페이지/이미지별 evidence text
            Round->>Sources: save(source, segment records, requestedBy, job access)
        end
        Round->>Jobs: markCompleted(recordCount)
        Note over Round,Jobs: 어느 단계든 실패하면 markFailed(reason) 후 Failed(jobId, reason)
    end
    Round-->>Worker: 분석한 job마다 Completed(jobId, recordCount) 또는 Failed(jobId, reason), 없으면 빈 목록
```

PDF·이미지 reference는 최대 20MB까지 받는다. PDF는 네 페이지 단위로 렌더링하고 이미지와 함께
추출 가능한 텍스트를 선택된 agent backend에 제공하며, 이미지는 하나의 segment로 해석한다. 원본 binary는 SHA-256으로
중복 제거해 SQLite에 저장하고 각 해석 source record가 같은 reference를 가리킨다. 따라서 해석 record를
채택한 canonical episode evidence에서 원본 파일과 해당 segment 해석을 함께 추적할 수 있다. 원본과
해석 record는 요청에서 지정한 동일한 access scope를 상속한다. job이 이 access를 함께 저장하므로 reference만
제출한 경우에도 worker가 해석 record를 같은 범위로 저장한다.

분석은 `:platform:llm`의 `CompletionClient`로 Claude Code CLI에서 실행한다. 호출마다 일회성 세션에서
호출자가 준 output schema로 응답을 받고 요청 종료 시 임시 파일을 정리한다. 모델·실행 제한과 CLI 설정은
`:platform:llm`의 Claude 구현이 소유한다.

## 실패 계약

- 등록되지 않은 작성자는 `UserAccessDeniedException`, 등록되지 않은 열람 허용 사용자는 `InvalidAllowedUsersException`으로 거절한다.
- 동일 source record가 다른 access scope로 이미 저장돼 있으면 기존 scope를 포함한
  `SourceAccessConflictException`으로 변환하여 호출자가 정확한 재등록 방법을 안내할 수 있게 한다.
- 접수 중 source·reference 저장과 job 등록 실패는 `SourceImportUnavailableException`으로 변환한다.
- record 저장과 job 등록은 별도 호출이다. 등록 전에 실패해도 저장된 record는 memory update가 추출한다. 같은 source를
  다시 제출하면 그 record는 이미 저장된 record로 센다.
- 채팅 제안을 저장할 때는 record 저장, job 등록, 제안 삭제가 한 `UnitOfWork`다. 실패하면 모두 취소되고 제안이 남는다.
- 주입 round의 실패(손상되었거나 지원하지 않는 reference, 빈 해석 결과)는 job에 마지막 오류로 남긴다. 실패한 job은 60초 뒤부터 다시 claim되며 시도가 5회에 이르면 `FAILED`로 남는다. 처리 중인
  job이 10분 안에 끝나지 않으면 다른 round가 다시 claim하고, 이전 시도의 완료·실패 기록은 무시된다.
- episode 추출과 그 실패는 job과 무관하다. `EpisodeExtractionQueue`가 source record마다 시도 횟수와 마지막 오류를 남긴다.

## 가족 주입 현황

- `HouseholdImportBacklog.backlogOf`는 `VIEW_IMPORT_STATUS` 권한(가족 ADMIN)만 부른다. 가족 구성원이 요청한 job의 상태별 수(대기·분석 중·실패)와
  최근 실패 20건(source 이름, 시도 횟수, 마지막 오류, 시각)을 SQL로 골라 돌려준다.
