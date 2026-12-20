import { useId, useState } from 'react'
import { Input } from '../../components'

/**
 * A text box with suggestions that appear as you type, like the airport boxes. The traveller can also type
 * something that is not in the list, and an empty box means "any".
 */
export function SuggestInput({
  id,
  value,
  options,
  placeholder,
  onChange,
}: {
  id: string
  value: string
  /** Already narrowed to what fits the typed text. */
  options: string[]
  placeholder: string
  onChange: (value: string) => void
}) {
  const listId = useId()
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  // nothing to suggest once the box holds exactly one of the options
  const shown = open ? options.filter((option) => option !== value).slice(0, 8) : []

  const choose = (text: string) => {
    onChange(text)
    setOpen(false)
    setActive(-1)
  }

  return (
    <div className="destination-input">
      <Input
        id={id}
        role="combobox"
        aria-expanded={shown.length > 0}
        aria-controls={listId}
        aria-autocomplete="list"
        autoComplete="off"
        value={value}
        placeholder={placeholder}
        onChange={(event) => {
          onChange(event.target.value)
          setOpen(true)
          setActive(-1)
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => window.setTimeout(() => setOpen(false), 120)}
        onKeyDown={(event) => {
          if (event.key === 'ArrowDown') {
            event.preventDefault()
            setOpen(true)
            setActive((current) => Math.min(current + 1, shown.length - 1))
          } else if (event.key === 'ArrowUp') {
            event.preventDefault()
            setActive((current) => Math.max(current - 1, 0))
          } else if (event.key === 'Enter' && active >= 0 && shown[active]) {
            event.preventDefault()
            choose(shown[active])
          } else if (event.key === 'Escape') {
            setOpen(false)
          }
        }}
      />
      {shown.length > 0 ? (
        <ul className="destination-input__list" id={listId} role="listbox">
          {shown.map((option, index) => (
            <li
              key={option}
              role="option"
              aria-selected={index === active}
              className={index === active ? 'is-active' : undefined}
              // mouse down, not click: the box loses focus (and closes the list) before a click lands
              onMouseDown={(event) => {
                event.preventDefault()
                choose(option)
              }}
            >
              {option}
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  )
}
