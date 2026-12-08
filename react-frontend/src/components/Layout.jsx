import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Bus,
  CalendarClock,
  CarFront,
  LayoutDashboard,
  LogOut,
  MapPinned,
  Menu,
  Route,
  UserCheck,
  UserCircle2,
  Users,
} from 'lucide-react';
import { healthApi } from '../api/endpoints';
import { useAuth } from '../context/AuthContext';
import { getInitials } from '../utils/formatters';

const ROUTE_TITLES = {
  '/dashboard': 'Dashboard',
  '/my-trips': 'My Commute Trips',
  '/profile': 'Account & Profile',
  '/trips': 'Trip Orchestration',
  '/employees': 'Employees & Accounts',
  '/pickup-areas': 'Pickup Zones',
  '/drivers': 'Driver Directory',
  '/vehicles': 'Vehicle Fleet',
};

export default function Layout() {
  const { user, isAdmin, logout } = useAuth();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [gatewayUp, setGatewayUp] = useState(null);
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    setSidebarOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    let active = true;
    const checkHealth = async () => {
      try {
        const res = await healthApi.getGatewayHealth();
        if (active) setGatewayUp(res?.status === 'UP');
      } catch {
        if (active) setGatewayUp(false);
      }
    };
    checkHealth();
    const timer = window.setInterval(checkHealth, 30000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, []);

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  const title = ROUTE_TITLES[location.pathname] || 'FleetPulse';

  return (
    <div className="app-shell">
      <div
        className={`sidebar-backdrop ${sidebarOpen ? 'open' : ''}`}
        onClick={() => setSidebarOpen(false)}
      />

      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="brand">
          <div className="brand-mark">
            <Bus size={20} />
          </div>
          <div>
            <div className="brand-title">FleetPulse</div>
            <div className="brand-sub">Employee Transport</div>
          </div>
        </div>

        <div className="nav-section-label">Workspace</div>
        <nav className="nav-list">
          <NavLink
            to="/dashboard"
            className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
          >
            <LayoutDashboard size={18} />
            <span>Dashboard</span>
          </NavLink>
          <NavLink
            to="/my-trips"
            className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
          >
            <CalendarClock size={18} />
            <span>My Trips</span>
          </NavLink>
          <NavLink
            to="/profile"
            className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
          >
            <UserCircle2 size={18} />
            <span>Profile & Security</span>
          </NavLink>
        </nav>

        {isAdmin && (
          <>
            <div className="nav-section-label">Admin Operations</div>
            <nav className="nav-list">
              <NavLink
                to="/trips"
                className={({ isActive }) =>
                  `nav-item ${isActive ? 'active' : ''}`
                }
              >
                <Route size={18} />
                <span>Trip Dispatch</span>
              </NavLink>
              <NavLink
                to="/employees"
                className={({ isActive }) =>
                  `nav-item ${isActive ? 'active' : ''}`
                }
              >
                <Users size={18} />
                <span>Employees</span>
              </NavLink>
              <NavLink
                to="/pickup-areas"
                className={({ isActive }) =>
                  `nav-item ${isActive ? 'active' : ''}`
                }
              >
                <MapPinned size={18} />
                <span>Pickup Zones</span>
              </NavLink>
              <NavLink
                to="/drivers"
                className={({ isActive }) =>
                  `nav-item ${isActive ? 'active' : ''}`
                }
              >
                <UserCheck size={18} />
                <span>Drivers</span>
              </NavLink>
              <NavLink
                to="/vehicles"
                className={({ isActive }) =>
                  `nav-item ${isActive ? 'active' : ''}`
                }
              >
                <CarFront size={18} />
                <span>Vehicles</span>
              </NavLink>
            </nav>
          </>
        )}

        <div className="sidebar-footer">
          <div className="user-chip">
            <div className="user-avatar">
              {getInitials(user?.fullName, user?.employeeCode)}
            </div>
            <div className="user-meta">
              <div className="user-name">{user?.fullName || user?.employeeCode}</div>
              <div className="user-role">
                {user?.employeeCode} · {user?.role}
              </div>
            </div>
          </div>

          <button
            type="button"
            className="btn btn-dark-ghost btn-sm"
            onClick={handleLogout}
          >
            <LogOut size={15} />
            Sign Out
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="mobile-menu-btn"
              onClick={() => setSidebarOpen(true)}
              aria-label="Open menu"
            >
              <Menu size={20} />
            </button>
            <span className="page-title-bar">{title}</span>
          </div>

          <div className="topbar-right">
            <div className="gateway-pill" title="API Gateway (:8081) Health">
              <span
                className={`gateway-dot ${
                  gatewayUp === true ? 'up' : gatewayUp === false ? 'down' : ''
                }`}
              />
              <span>
                {gatewayUp === true
                  ? 'Gateway Online'
                  : gatewayUp === false
                    ? 'Gateway Offline'
                    : 'Checking Gateway'}
              </span>
            </div>
          </div>
        </header>

        <main className="content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
