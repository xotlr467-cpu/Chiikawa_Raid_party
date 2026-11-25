# Specification Analysis Report: 007-ts-leave-and-fit

**점검한 날**: 2026-11-25 · **도구**: speckit-analyze (spec.md · plan.md · tasks.md · constitution)

| ID | Category | Severity | Location(s) | Summary | 처리 |
|----|----------|----------|-------------|---------|------|
| I1 | 용어 어긋남 | MEDIUM | plan.md Project Structure·구현 순서 | 화면 사진 뒤 바뀐 결정(새 글은 채팅 줄의 최근 글 칸에서 강조)과 달리 "잠깐 보이는 새 글"(판 위 말풍선)로 남아 있음 | plan.md를 "최근 글 칸"으로 고침 |
| I2 | 용어 어긋남 | LOW | spec.md Status | "명세 작성"으로 남아 있음 | "구현·자동 확인 완료, 직접 확인 대기"로 고침 |
| I3 | 용어 | LOW | spec FR-010 "알림 줄" / contracts "알림 말풍선" | 같은 것을 두 이름으로 부름 | 그대로 둠: FR-010이 "알림 줄이 겹쳐 보인다"를, 계약이 그 모양(말풍선)을 정하므로 뜻이 같다 |
| C1 | 확인 빈틈 | MEDIUM | SC-001·SC-004, FR-005, FR-011 | 창 닫기(X) 확인, 창 최소 크기 강제, 최대화 창에서 10번 누르기는 자동 시험·화면 사진으로 확인하지 못함 | 사람 확인 T023에 이미 들어 있음. verification.md 4번에 적음 |
| C2 | 확인 빈틈 | LOW | FR-009 (1·2인 전투) | 화면 사진은 3인 전투만 찍음 | 3인이 가장 붐비는 배치라 1·2인은 같은 자리에 사람이 줄어든다. T023에서 함께 본다 |
| D1 | 데이터 | LOW | data-model 1번 표 | 판 진행 중 안내의 "남은 사람이 없으면 판이 끝남"이 표에 없음 | data-model 표에 더함 |

**Coverage Summary**

| Requirement | Task | 비고 |
|---|---|---|
| FR-001~004 | T004·T005·T014·T015 | 확인 창 동작은 화면 사진 도구로 확인(verification 3번) |
| FR-005 | T016 | 사람 확인 T023 |
| FR-006 | T015 | 화면 바뀜·두 번 누름 확인 |
| FR-007 | — (바꾸지 않음) | 서버·공통·콘솔 변경 없음 |
| FR-008, FR-012 | T002·T003·T017 | 배율 시험, 클릭 정확도는 T023 |
| FR-009, FR-010 | T009·T010·T011 | 화면 사진 |
| FR-011 | T018 | T023 |
| FR-013~016 | T006·T007·T012·T013 | ChatFold 시험, 화면 사진 |
| FR-017 | T008 (006 시험 그대로) | GameSessionChatTest 전체 통과 |
| FR-018 | T002~T008 | 화면 없는 시험 17개 |
| SC-001~005 | T011·T019·T021·T023 | |

**Constitution Alignment**: 문제 없음. 서버 기준(I)·통신 형식(II) 변경 없음, 1~3인(IV) 같은 배치, 화면 스레드 갱신(V), 가지·번호·커밋 규칙 준수.

**Unmapped Tasks**: 없음.

**Metrics**: 요구 18개 + 성공 기준 5개, 할 일 23개, 할 일이 있는 요구 100%(FR-007은 "바꾸지 않음" 요구), 모호 0, 중복 0, CRITICAL 0.

**Next Actions**: I1·I2·D1을 고쳤다. 남은 것은 사람 확인 T023뿐이다.
