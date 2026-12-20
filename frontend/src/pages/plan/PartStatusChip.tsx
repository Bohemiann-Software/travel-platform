import { PART_STATUS_LABEL, type PartStatus } from './saved-packages'

export function PartStatusChip({ status }: { status: PartStatus }) {
  return <span className={`pkg-chip pkg-chip--${status}`}>{PART_STATUS_LABEL[status]}</span>
}
