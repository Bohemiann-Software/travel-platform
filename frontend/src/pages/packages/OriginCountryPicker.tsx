import { Card } from '../../components'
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

/** The same choice as a setting on the profile page, with every country to pick from. */
export function OriginCountrySetting() {
  const [code, setCode] = useOriginCountry()
  const options = originCountries([])
  return (
    <div className="origin-setting">
      <Card
        header={
          <div className="profile-card__head">
            <div>
              <h2 className="profile-card__title">Where do you travel from?</h2>
              <p className="profile-card__subtitle">Saved in this browser as soon as you choose</p>
            </div>
          </div>
        }
      >
        <div className="origin-setting__body">
          <p className="origin-setting__text">
            Packages that start in this country come first on your home page and in the package list. You can still
            search any other country there.
          </p>
          <div className="origin-setting__control">
            <label className="origin-setting__label" htmlFor="origin-setting-country">
              I travel from
            </label>
            <select
              id="origin-setting-country"
              className="select origin-setting__select"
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
          </div>
        </div>
      </Card>
    </div>
  )
}
