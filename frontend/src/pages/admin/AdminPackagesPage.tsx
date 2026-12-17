import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  PageHeader,
  PriceTag,
  Skeleton,
  Table,
  useToast,
} from '../../components'
import type { TableColumn } from '../../components'
import { deletePackage, searchPackages, type PackageResponse } from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'
import { AdminPackageForm } from './AdminPackageForm'

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

export function AdminPackagesPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const editParam = searchParams.get('edit')
  const destination = searchParams.get('destination') ?? ''
  const keyword = searchParams.get('keyword') ?? ''
  const filterKey = JSON.stringify([destination, keyword])
  const { showToast } = useToast()
  const [packageToDeactivate, setPackageToDeactivate] = useState<PackageResponse | null>(null)
  const [deactivating, setDeactivating] = useState(false)

  const packages = useAsync(
    () =>
      searchPackages({
        destination: destination || undefined,
        keyword: keyword || undefined,
      }),
    [filterKey],
      { enabled: editParam === null },
  )

  const columns: TableColumn<PackageResponse>[] = [
    {
      key: 'package',
      header: 'Package',
      render: (packageItem) => packageItem.title,
    },
    {
      key: 'destination',
      header: 'Destination',
      render: (packageItem) => packageItem.destination,
    },
    {
      key: 'nights',
      header: 'Nights',
      render: (packageItem) => `${packageNights(packageItem)} nights`,
    },
    {
      key: 'price',
      header: 'From',
      render: (packageItem) => (
        <PriceTag
          amount={packageItem.pricePerPerson}
          currency={packageItem.currency}
          unit="per person"
        />
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (packageItem) => (
        <>
          <Link to={`/admin/packages?edit=${packageItem.id}`}>Edit</Link>
          {' '}
          <Button
            variant="danger"
            size="sm"
            aria-label={`Deactivate ${packageItem.title}`}
            onClick={() => setPackageToDeactivate(packageItem)}
          >
            Deactivate
          </Button>
        </>
      ),
    },
  ]

  const submitSearch = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const formData = new FormData(event.currentTarget)
    const nextDestination = String(formData.get('destination') ?? '').trim()
    const nextKeyword = String(formData.get('keyword') ?? '').trim()
    const nextParams = new URLSearchParams()
    if (nextDestination) nextParams.set('destination', nextDestination)
    if (nextKeyword) nextParams.set('keyword', nextKeyword)
    setSearchParams(nextParams)
  }

  const confirmDeactivation = async () => {
    if (!packageToDeactivate) return

    setDeactivating(true)
    try {
      await deletePackage(packageToDeactivate.id)
      showToast(`${packageToDeactivate.title} was deactivated.`, 'success')
      setPackageToDeactivate(null)
      packages.reload()
    } catch (error) {
      showToast(
        error instanceof Error ? error.message : 'Could not deactivate this package.',
        'error',
      )
    } finally {
      setDeactivating(false)
    }
  }

  const resultRows = packages.data ?? []

  const closeEditor = () => {
    const nextParams = new URLSearchParams(searchParams)
    nextParams.delete('edit')
    setSearchParams(nextParams)
  }

  if (editParam !== null) {
    if (editParam === 'new') {
      return (
        <AdminPackageForm
          packageId={null}
          onCancel={closeEditor}
          onSaved={() => {
            closeEditor()
            packages.reload()
          }}
        />
      )
    }

    const packageId = Number(editParam)
    if (!Number.isSafeInteger(packageId) || packageId < 1) {
      return (
        <>
          <PageHeader title="Package editor" />
          <EmptyState
            title="Invalid package id"
            action={
              <Button variant="secondary" onClick={closeEditor}>
                Back to packages
              </Button>
            }
          />
        </>
      )
    }

    return (
      <AdminPackageForm
        packageId={packageId}
        onCancel={closeEditor}
        onSaved={() => {
          closeEditor()
          packages.reload()
        }}
      />
    )
  }

  return (
    <>
      <PageHeader
        title="Packages"
        subtitle="Manage active travel packages."
        actions={
          <Link className="btn btn--accent" to="/admin/packages?edit=new">
            New package
          </Link>
        }
      />

      <form key={filterKey} className="search-bar" onSubmit={submitSearch}>
        <div className="search-bar__fields">
          <FormField id="admin-package-search" label="Search packages">
            <Input
              id="admin-package-search"
              name="keyword"
              defaultValue={keyword}
              placeholder="Package name or city"
            />
          </FormField>
          <FormField id="admin-package-destination" label="Destination">
            <Input
              id="admin-package-destination"
              name="destination"
              defaultValue={destination}
              placeholder="Anywhere"
            />
          </FormField>
          <Button type="submit">Search</Button>
        </div>
      </form>

      <p className="result-meta" role="status" aria-live="polite">
        {packages.loading ? 'Loading packages…' : `${resultRows.length} active packages`}
      </p>

      {packages.error ? (
        <ErrorMessage message={packages.error} onRetry={packages.reload} />
      ) : packages.loading ? (
        <Skeleton lines={6} height={18} />
      ) : resultRows.length > 0 ? (
        <Table
          columns={columns}
          rows={resultRows}
          keyOf={(packageItem) => packageItem.id}
          caption="Active travel packages"
          emptyTitle="No active packages"
        />
      ) : (
        <EmptyState
          title="No active packages"
          description="Try a different search or create a package."
          action={<Link to="/admin/packages?edit=new">New package</Link>}
        />
      )}

      <ConfirmDialog
        open={packageToDeactivate !== null}
        title="Deactivate package?"
        message={
          packageToDeactivate
            ? `“${packageToDeactivate.title}” will be removed from the active package list.`
            : ''
        }
        confirmLabel="Deactivate package"
        loading={deactivating}
        onConfirm={confirmDeactivation}
        onClose={() => setPackageToDeactivate(null)}
      />
    </>
  )
}
