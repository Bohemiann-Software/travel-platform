import { useEffect, useRef, useState } from 'react'
import type { HotelImage } from '../../api/hotels'

export interface HotelGalleryProps {
  hotelName: string
  images: HotelImage[]
}

/**
 * Compact 3-photo hero grid backed by an accessible lightbox viewer.
 *
 * Only three thumbnails render on the page itself so the detail view stays
 * scannable, while every tile (and the "View all N photos" pill when more
 * photos exist) opens a focused lightbox with keyboard navigation and a
 * curated thumbnail strip.
 */
export function HotelGallery({ hotelName, images }: HotelGalleryProps) {
  const [activeIndex, setActiveIndex] = useState<number | null>(null)
  const dialogRef = useRef<HTMLDivElement>(null)
  const openerRef = useRef<Element | null>(null)

  const openAt = (index: number) => {
    openerRef.current = document.activeElement
    setActiveIndex(index)
  }

  const close = () => {
    setActiveIndex(null)
  }

  useEffect(() => {
    if (activeIndex === null) return

    const dialog = dialogRef.current
    dialog?.focus()

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        setActiveIndex(null)
      } else if (event.key === 'ArrowRight' && images.length > 1) {
        event.preventDefault()
        setActiveIndex((current) => (current === null ? 0 : (current + 1) % images.length))
      } else if (event.key === 'ArrowLeft' && images.length > 1) {
        event.preventDefault()
        setActiveIndex((current) =>
          current === null ? 0 : (current - 1 + images.length) % images.length,
        )
      }
    }

    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      if (openerRef.current instanceof HTMLElement) {
        openerRef.current.focus()
      }
    }
  }, [activeIndex, images.length])

  if (images.length === 0) {
    return (
      <div className="gallery">
        <div className="gallery__item gallery__item--main">
          <span>No photo from the provider</span>
        </div>
      </div>
    )
  }

  const preview = images.slice(0, 3)
  const activeImage = activeIndex === null ? null : images[activeIndex] ?? images[0]

  const altFor = (image: HotelImage, index: number) =>
    image.caption ? `${hotelName}: ${image.caption}` : `${hotelName}, photo ${index + 1}`

  return (
    <>
      <div className={`gallery${preview.length === 1 ? ' gallery--single' : ''}`}>
        {preview.map((image, index) => {
          const isMoreTile = index === 2 && images.length > 3
          return (
            <button
              key={image.url}
              type="button"
              className={`gallery__item gallery__item--interactive${index === 0 ? ' gallery__item--main' : ''}`}
              onClick={() => openAt(index)}
              aria-label={
                isMoreTile
                  ? `View all ${images.length} photos of ${hotelName}`
                  : `View photo ${index + 1} of ${images.length} for ${hotelName}`
              }
            >
              <img
                src={image.url}
                alt={altFor(image, index)}
                loading={index === 0 ? undefined : 'lazy'}
              />
              {isMoreTile ? (
                <span className="gallery__count">View all {images.length} photos</span>
              ) : null}
            </button>
          )
        })}
      </div>

      {activeIndex !== null && activeImage ? (
        <div
          className="lightbox-backdrop"
          onClick={(event) => {
            if (event.target === event.currentTarget) close()
          }}
        >
          <div
            className="lightbox"
            role="dialog"
            aria-modal="true"
            aria-label={`${hotelName} photo gallery`}
            tabIndex={-1}
            ref={dialogRef}
          >
            <div className="lightbox__header">
              <div className="lightbox__meta">
                <span className="lightbox__counter">
                  {activeIndex + 1} / {images.length}
                </span>
                {activeImage.caption ? (
                  <span className="lightbox__caption">{activeImage.caption}</span>
                ) : null}
              </div>
              <button
                type="button"
                className="lightbox__close"
                onClick={close}
                aria-label="Close photo gallery"
              >
                Close
              </button>
            </div>

            <div className="lightbox__stage">
              {images.length > 1 ? (
                <button
                  type="button"
                  className="lightbox__nav lightbox__nav--prev"
                  onClick={() =>
                    setActiveIndex((current) =>
                      current === null ? 0 : (current - 1 + images.length) % images.length,
                    )
                  }
                  aria-label="Previous photo"
                >
                  ‹
                </button>
              ) : null}

              <img
                className="lightbox__img"
                src={activeImage.url}
                alt={altFor(activeImage, activeIndex)}
              />

              {images.length > 1 ? (
                <button
                  type="button"
                  className="lightbox__nav lightbox__nav--next"
                  onClick={() =>
                    setActiveIndex((current) =>
                      current === null ? 0 : (current + 1) % images.length,
                    )
                  }
                  aria-label="Next photo"
                >
                  ›
                </button>
              ) : null}
            </div>

            {images.length > 1 ? (
              <div className="lightbox__thumbs" aria-label="Photo thumbnails">
                {images.map((image, index) => (
                  <button
                    key={image.url}
                    type="button"
                    className={`lightbox__thumb${index === activeIndex ? ' lightbox__thumb--active' : ''}`}
                    onClick={() => setActiveIndex(index)}
                    aria-label={`Photo ${index + 1}`}
                    aria-current={index === activeIndex ? 'true' : undefined}
                  >
                    <img src={image.url} alt="" loading="lazy" />
                  </button>
                ))}
              </div>
            ) : null}
          </div>
        </div>
      ) : null}
    </>
  )
}
