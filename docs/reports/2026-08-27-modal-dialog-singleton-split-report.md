# 작업 보고서 — 모달/다이얼로그 싱글턴 분리 (프론트)

- 작성일: 2026-08-27
- 승인: 사용자 직접 지시("modal 이랑 alert 를 각각 개별 싱글톤으로 구현")
- 파일: 05-06.hanadream_web_new `src/contexts/ModalContext.tsx` (단독)

## 배경 (버그)
openModal / showAlert / showConfirm / apiError 핸들러가 **하나의 modalConfig 단일 상태**를 공유.
showAlert 등이 `setModalConfig(...)`로 상태를 통째 교체 → 기존 openModal 모달이 덮여 닫힘(스택 부재).

## 변경
- 상태 2개로 분리: `modalConfig`(openModal 전용) + `dialogConfig`(alert/confirm/error 전용).
- `closeDialog` 추가. showAlert/showConfirm/apiError 의 setModalConfig → `setDialogConfig` 로 교체.
- `<Modal>` 두 개 조건부 렌더. dialog 는 `z-index:10000` 래퍼로 일반 모달(backdrop 9999) 위.
- `useModal()` 공개 API(`openModal`,`closeModal`) 무변경. dialogBridge.ts 무변경.

## 계약 근거
Modal: 확인=`onConfirm?.()`→`onClose()`, 취소/X=`onCancel?.()`→`onClose()` (Modal.tsx 12-19).
→ resolve 는 onConfirm/onCancel, 리셋은 onClose(closeDialog) 로 분리되어 기존 시맨틱 유지.

## 무영향
- 소비처 다수의 `useModal()` 계약 유지. 백엔드 무관.

## 검증
- 편집만(타입체크/빌드 미실행). 스모크: openModal 위 alert 겹침·하부 유지·resolve, apiError 레이어, z-index 최상단, typecheck/build.
