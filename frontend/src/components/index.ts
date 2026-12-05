/**
 * Shared component library (WBS-13.6).
 * Import from here: `import { Button, Card } from '../components'`.
 *
 * This file grows with the stack: layout, form and the two primitives they need
 * in this PR; the data-display components are added in the next PR.
 */

// layout
export { AppLayout } from './layout/AppLayout'
export { AdminLayout } from './layout/AdminLayout'
export { AuthShell } from './layout/AuthShell'
export { SearchLayout } from './layout/SearchLayout'
export { Container } from './layout/Container'
export { Footer } from './layout/Footer'
export { Grid } from './layout/Grid'
export { ModulePlaceholder } from './layout/ModulePlaceholder'
export { Navbar } from './layout/Navbar'
export { PageHeader } from './layout/PageHeader'
export { SkipLink } from './layout/SkipLink'

// form
export { Button } from './form/Button'
export type { ButtonProps, ButtonSize, ButtonVariant } from './form/Button'
export { CheckboxGroup } from './form/CheckboxGroup'
export { DateInput } from './form/DateInput'
export { FormField } from './form/FormField'
export { Input } from './form/Input'
export { NumberStepper } from './form/NumberStepper'
export { RadioGroup } from './form/RadioGroup'
export { RatingInput } from './form/RatingInput'
export { SearchBar } from './form/SearchBar'
export type { SearchTab } from './form/SearchBar'
export { Select } from './form/Select'
export type { SelectOption } from './form/Select'
export { Textarea } from './form/Textarea'

// data-display primitives used by the layout and form layers
export { Badge } from './data/Badge'
export type { BadgeTone } from './data/Badge'
export { Spinner } from './data/Spinner'
