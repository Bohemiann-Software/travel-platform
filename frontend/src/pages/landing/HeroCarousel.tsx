import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import type { LandingSlide } from './landing-content'

const SLIDE_SECONDS = 7

function prefersReducedMotion(): boolean {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * The turning photo band at the top of the opening page. It turns by itself every few seconds, stops while the
 * pointer or keyboard focus is on it, and does not turn by itself at all for people who asked their system for
 * less motion. Every slide can also be reached with the arrows and the dots.
 */
export function HeroCarousel({ slides }: { slides: LandingSlide[] }) {
  const [index, setIndex] = useState(0)
  const [hovered, setHovered] = useState(false)
  const [focused, setFocused] = useState(false)
  // people who asked their system for less motion get a band that only turns with the arrows and dots
  const paused = prefersReducedMotion()

  const count = slides.length
  const turning = !paused && !hovered && !focused && count > 1

  useEffect(() => {
    if (!turning) return
    const timer = window.setInterval(() => setIndex((current) => (current + 1) % count), SLIDE_SECONDS * 1000)
    return () => window.clearInterval(timer)
  }, [turning, count])

  const go = (target: number) => setIndex(((target % count) + count) % count)

  return (
    <section
      className="hero-carousel"
      aria-roledescription="carousel"
      aria-label="Places to go"
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      onFocus={() => setFocused(true)}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false)
      }}
    >
      <div className="hero-carousel__slides" aria-live={turning ? 'off' : 'polite'}>
        {slides.map((slide, position) => {
          const active = position === index
          return (
            <article
              key={slide.id}
              className={`hero-slide${active ? ' is-active' : ''}`}
              aria-roledescription="slide"
              aria-label={`${position + 1} of ${count}`}
              aria-hidden={!active}
              inert={!active}
            >
              <div className="hero-slide__body">
                {slide.badge ? <span className="hero-slide__badge">{slide.badge}</span> : null}
                <h2 className="hero-slide__title">{slide.title}</h2>
                <p className="hero-slide__text">{slide.text}</p>
                {/^https?:\/\//.test(slide.ctaTo) ? (
                  <a className="btn btn--accent btn--lg" href={slide.ctaTo} rel="noopener noreferrer">
                    {slide.ctaLabel}
                  </a>
                ) : (
                  <Link className="btn btn--accent btn--lg" to={slide.ctaTo}>
                    {slide.ctaLabel}
                  </Link>
                )}
              </div>
              <div className="hero-slide__media">
                <img className="hero-slide__photo" src={slide.image} alt={slide.imageAlt} />
              </div>
            </article>
          )
        })}
      </div>

      {count > 1 ? (
        <div className="hero-carousel__controls">
          <div className="hero-carousel__dots">
            {slides.map((slide, position) => (
              <button
                key={slide.id}
                type="button"
                className={`hero-carousel__dot${position === index ? ' is-active' : ''}`}
                aria-label={`Show slide ${position + 1}: ${slide.title}`}
                aria-current={position === index ? 'true' : undefined}
                onClick={() => go(position)}
              />
            ))}
          </div>
          <div className="hero-carousel__arrows">
            <button type="button" className="hero-carousel__arrow" aria-label="Previous slide" onClick={() => go(index - 1)}>
              ‹
            </button>
            <button type="button" className="hero-carousel__arrow" aria-label="Next slide" onClick={() => go(index + 1)}>
              ›
            </button>
          </div>
        </div>
      ) : null}
    </section>
  )
}
