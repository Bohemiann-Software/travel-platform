import { Button } from '../form/Button'

/**
 * Renders a failed request. The message comes from the backend envelope
 * (ApiError.message), never from a raw exception string.
 */
export function ErrorMessage({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="error-message" role="alert">
      <span>{message}</span>
      {onRetry ? (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          Try again
        </Button>
      ) : null}
    </div>
  )
}
