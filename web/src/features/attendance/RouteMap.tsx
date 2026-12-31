import 'leaflet/dist/leaflet.css';

import { Box } from '@mui/material';
import L from 'leaflet';
import { useEffect, useRef } from 'react';

import type { Schemas } from '../../api/client';
import { tokenValue } from '../../styles/token';
import { time } from './api';

type Point = Schemas['RoutePoint'];

const TASK_SOURCES = new Set(['TASK_START', 'TASK_REACHED', 'TASK_DONE']);

/**
 * Route of the day on an OpenStreetMap map (ADR-005). Loaded lazily from RouteView only.
 * Burgundy line = the path; green dot = first point, red dot = last point, orange dots = outside-work proof,
 * small burgundy dots = the other points. OSM tile policy: attribution shown, tiles fetched only while the map is open.
 */
export default function RouteMap({ points }: { points: Point[] }) {
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!box.current || points.length === 0) return;
    const map = L.map(box.current, { scrollWheelZoom: false });
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);

    // The map library needs real colour values, so read them from tokens.css.
    const path = tokenValue('--bh-brand');
    const latLngs = points.map((p) => [p.lat!, p.lng!] as L.LatLngTuple);
    L.polyline(latLngs, { color: path, weight: 3, opacity: 0.8 }).addTo(map);
    points.forEach((p, i) => {
      const first = i === 0;
      const last = i === points.length - 1;
      const task = TASK_SOURCES.has(p.source ?? '');
      const color = first ? tokenValue('--bh-good') : last ? tokenValue('--bh-bad') : task ? tokenValue('--bh-chart-2') : path;
      L.circleMarker([p.lat!, p.lng!], { radius: first || last || task ? 7 : 4, color, fillColor: color, fillOpacity: 0.9 })
        .bindTooltip(`${time(p.at)}${first ? ' · First' : ''}${last ? ' · Last' : ''}${p.mocked ? ' · Fake location app' : ''}`)
        .addTo(map);
    });
    if (latLngs.length === 1) map.setView(latLngs[0], 15);
    else map.fitBounds(L.latLngBounds(latLngs), { padding: [24, 24], maxZoom: 16 });
    return () => {
      map.remove();
    };
  }, [points]);

  return <Box ref={box} aria-label="Route map" sx={{ height: 360, borderRadius: 1, overflow: 'hidden', zIndex: 0 }} />;
}
