import type { PackageResponse } from '../../api/packages'
import { countryName, originCountries, useOriginCountry } from '../../lib/origin-country'

/**
 * "Starting from" on the opening page and the home page: the visitor says which country they travel from, and the
 * packages that fly from there come first. The choice is kept and also used by the package list.
 */
export function OriginCountryPicker({ packages, none }: { packages: PackageResponse[]; none: boolean }) {
  const [code, setCode] = useOriginCountry()
  const options = originCountries(packages)
  // a saved country that no package starts in yet still has to be shown, or the box would look empty
  if (code && !options.some((option) => option.code === code.toUpperCase())) {
    options.push({ code: code.toUpperCase(), name: countryName(code) })
  }
  if (options.length === 0) return null

  return (
    <div className="origin-picker">
      <label className="origin-picker__label" htmlFor="origin-country">
        I travel from
      </label>
      <select
        id="origin-country"
        className="origin-picker__select"
        value={code.toUpperCase()}
        onChange={(event) => setCode(event.target.value)}
      >
        <option value="">Any country</option>
        {options.map((option) => (
          <option key={option.code} value={option.code}>
            {option.name}
          </option>
        ))}
      </select>
      {none ? (
        <p className="origin-picker__note" role="status">
          No package starts in {countryName(code)} yet, so here are all of them.
        </p>
      ) : null}
    </div>
  )
}
