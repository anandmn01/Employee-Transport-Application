# FleetPulse · React Frontend (`react-frontend/`)

React + Vite web UI built specifically for the `microservices/` backend behind `api-gateway` (`http://localhost:8081`).

## Features
- **Auth & Bootstrap**: Employee/Admin login (`POST /api/auth/login`) and First-Time Admin Bootstrap (`POST /api/auth/bootstrap-admin`), plus session hydration (`GET /api/auth/me` + `GET /api/employees/me`).
- **Commuter Portal (`EMPLOYEE` & `ADMIN`)**: Dashboard hero card, full personal schedule (`GET /api/trips/my`), trip passenger rosters (`GET /api/trips/{id}/passengers`), and self-service password updates (`PUT /api/auth/change-password`).
- **Admin Operations (`ADMIN`)**:
  - **Trip Dispatch (`/trips`)**: Filter trips (`tripDate`, `shift`, `status`), create trips, preview/confirm automated pickup-zone groups (`/api/trips/group-preview`, `/api/trips/confirm-group`), assign driver & vehicle, transition trip workflow statuses, and add/remove passengers (`POST`/`DELETE /api/trips/{id}/employees/{employeeId}`).
  - **Employees (`/employees`)**: Paginated & sortable directory, create/edit/deactivate/reactivate employees, provision login accounts (`POST /api/auth/accounts`), and reset passwords (`PUT /api/auth/accounts/{employeeCode}/password`).
  - **Pickup Zones (`/pickup-areas`)**, **Drivers (`/drivers`)**, **Vehicles (`/vehicles`)**: Full CRUD and active/inactive lifecycle controls.

## Running Locally

1. Ensure the `microservices/` stack (`discovery-server`, services, `api-gateway` on `:8081`) is running.
2. Optionally create `.env` from `.env.example`:
   ```bash
   cp .env.example .env
   ```
3. Install dependencies and start the Vite dev server:
   ```bash
   cd react-frontend
   npm install
   npm run dev
   ```
4. Open `http://localhost:5173`.
