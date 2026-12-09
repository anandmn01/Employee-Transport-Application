CREATE UNIQUE INDEX IF NOT EXISTS uk_trips_driver_schedule_active
    ON public.trips (driver_id, trip_date, shift, direction)
    WHERE driver_id IS NOT NULL AND status <> 'CANCELLED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_trips_vehicle_schedule_active
    ON public.trips (vehicle_id, trip_date, shift, direction)
    WHERE vehicle_id IS NOT NULL AND status <> 'CANCELLED';
