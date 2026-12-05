/** Placeholder bars shown while a list or card is loading. */
export function Skeleton({ lines = 3, height = 12 }: { lines?: number; height?: number }) {
  return (
    <div aria-hidden="true">
      {Array.from({ length: lines }).map((_, index) => (
        <span
          key={index}
          className="skeleton"
          style={{ height, width: index === lines - 1 ? '60%' : '100%' }}
        />
      ))}
    </div>
  )
}
