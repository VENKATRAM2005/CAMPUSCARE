
import React from 'react';
import { UserSession, Role } from '../types';
import { Shield, LogOut, User, Building2 } from 'lucide-react';

interface LayoutProps {
  children: React.ReactNode;
  session: UserSession | null;
  onLogout: () => void;
}

const Layout: React.FC<LayoutProps> = ({ children, session, onLogout }) => {
  return (
    <div className="min-h-screen flex flex-col bg-slate-50">
      <header className="sticky top-0 z-50 border-b border-slate-200/80 bg-white/95 shadow-sm backdrop-blur">
        <div className="mx-auto w-full max-w-7xl px-4 sm:px-6 lg:px-8">
          <div className="flex justify-between h-16 items-center">
            <div className="flex items-center space-x-2">
              <Shield className="h-8 w-8 text-blue-600" />
              <span className="text-lg font-bold tracking-tight text-slate-900">CampusCare</span>
            </div>

            {session && (
              <div className="flex items-center space-x-4">
                <div className="hidden md:flex flex-col items-end mr-2">
                  <span className="text-sm font-semibold text-slate-700">{session.name}</span>
                  <span className="text-xs text-slate-500 uppercase tracking-widest">{session.role} {session.department ? `| ${session.department}` : ''}</span>
                </div>
                <button
                  onClick={onLogout}
                  aria-label="Log out" className="inline-flex min-h-10 min-w-10 items-center justify-center rounded-xl text-slate-600 transition-colors hover:bg-red-50 hover:text-red-700"
                  title="Logout"
                >
                  <LogOut className="h-5 w-5" />
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      <main className="flex-1 mx-auto w-full max-w-7xl px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
        {children}
      </main>

      <footer className="bg-white border-t border-slate-200 py-6">
        <div className="max-w-7xl mx-auto px-4 text-center">
          <p className="text-sm text-slate-500">
            &copy; {new Date().getFullYear()} CampusCare Enterprise. Intelligent Governance for Higher Education.
          </p>
        </div>
      </footer>
    </div>
  );
};

export default Layout;
