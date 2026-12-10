import type { CSSProperties, ReactNode } from 'react'

/** Card grid; `columns` is the desktop column count (1 on mobile). */
export function Grid({ columns = 3, children }: { columns?: number; children: ReactNode }) {
  const style = { '--grid-columns': columns } as CSSProperties
  return (
    <div className="grid" style={style}>
      {children}
    </div>
  )
}
