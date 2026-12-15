import { useEffect, useRef } from 'react'
import {
  BarController,
  BarElement,
  CategoryScale,
  Chart,
  Legend,
  LinearScale,
  Tooltip,
} from 'chart.js'
import { Card } from '../../components'

Chart.register(BarController, BarElement, CategoryScale, LinearScale, Legend, Tooltip)

type Series = { label: string; data: number[]; backgroundColor: string }

export default function BarChart({
  title,
  labels,
  series,
}: {
  title: string
  labels: string[]
  series: Series[]
}) {
  const canvas = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    if (!canvas.current) return
    const chart = new Chart(canvas.current, {
      type: 'bar',
      data: { labels, datasets: series },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        scales: { y: { beginAtZero: true } },
      },
    })
    return () => chart.destroy()
  }, [labels, series])
  return (
    <Card header={<h2>{title}</h2>}>
      <div className="admin-chart">
        <canvas ref={canvas} aria-label={title} role="img" />
      </div>
      <details>
        <summary>View chart values</summary>
        <table className="table">
          <caption className="visually-hidden">{title}</caption>
          <thead>
            <tr>
              <th scope="col">Period</th>
              {series.map((s) => (
                <th scope="col" key={s.label}>
                  {s.label}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {labels.map((label, i) => (
              <tr key={label}>
                <th scope="row">{label}</th>
                {series.map((s) => (
                  <td key={s.label}>{s.data[i]}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </Card>
  )
}
