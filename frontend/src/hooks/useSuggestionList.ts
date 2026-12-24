import { useState, type KeyboardEvent } from 'react'

/** Opening, arrow keys, Enter and Escape of a list of suggestions under a text box. */
export function useSuggestionList(count: number, choose: (index: number) => void) {
  const [open, setOpen] = useState(false)
  const [highlighted, setHighlighted] = useState(-1)
  const listed = open && count > 0
  const active = listed && highlighted < count ? highlighted : -1

  const show = () => {
    setOpen(true)
    setHighlighted(-1)
  }
  const hide = () => setOpen(false)
  const pick = (index: number) => {
    choose(index)
    setOpen(false)
    setHighlighted(-1)
  }

  const onKeyDown = (event: KeyboardEvent) => {
    if (listed && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
      event.preventDefault()
      const down = event.key === 'ArrowDown'
      setHighlighted(active < 0 && !down ? count - 1 : (active + (down ? 1 : -1) + count) % count)
    } else if (event.key === 'Enter' && active >= 0) {
      // the first Enter picks from the list; it does not send the form yet
      event.preventDefault()
      pick(active)
    } else if (event.key === 'Enter' || event.key === 'Escape') {
      hide()
    }
  }

  const optionProps = (index: number) => ({
    role: 'option',
    'aria-selected': index === active,
    // keep the focus in the box, or leaving it would close the list before the click lands
    onMouseDown: (event: { preventDefault: () => void }) => event.preventDefault(),
    onClick: () => pick(index),
  })

  return { open, listed, active, show, hide, onKeyDown, optionProps }
}
