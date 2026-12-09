ALTER TABLE public.trip_passengers
    ADD COLUMN IF NOT EXISTS trip_date date,
    ADD COLUMN IF NOT EXISTS shift varchar(20),
    ADD COLUMN IF NOT EXISTS direction varchar(30),
    ADD COLUMN IF NOT EXISTS is_active boolean NOT NULL DEFAULT true;

UPDATE public.trip_passengers tp
SET trip_date = t.trip_date,
    shift = t.shift,
    direction = t.direction
FROM public.trips t
WHERE tp.trip_id = t.id
  AND (tp.trip_date IS NULL OR tp.shift IS NULL OR tp.direction IS NULL);

ALTER TABLE public.trip_passengers
    ALTER COLUMN trip_date SET NOT NULL,
    ALTER COLUMN shift SET NOT NULL,
    ALTER COLUMN direction SET NOT NULL,
    ALTER COLUMN is_active SET NOT NULL;

CREATE OR REPLACE FUNCTION public.set_trip_passenger_assignment_details()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    SELECT t.trip_date, t.shift, t.direction
    INTO NEW.trip_date, NEW.shift, NEW.direction
    FROM public.trips t
    WHERE t.id = NEW.trip_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Trip % does not exist', NEW.trip_id;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_set_trip_passenger_assignment_details ON public.trip_passengers;

CREATE TRIGGER trg_set_trip_passenger_assignment_details
    BEFORE INSERT OR UPDATE OF trip_id ON public.trip_passengers
    FOR EACH ROW
    EXECUTE FUNCTION public.set_trip_passenger_assignment_details();

CREATE UNIQUE INDEX IF NOT EXISTS uk_employee_trip_schedule_active
    ON public.trip_passengers (employee_id, trip_date, shift, direction)
    WHERE is_active = true;
