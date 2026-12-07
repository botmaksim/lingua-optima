/**
 * @file Footer.tsx
 * @brief Application footer component containing branding, privacy notices, and navigation links.
 */

import React from 'react';
import { Link } from 'react-router-dom';

/**
 * @brief Global footer bar component.
 * @return React component element.
 */
export const Footer: React.FC = () => {
  return (
    <footer className="bg-white border-t border-slate-200 mt-auto py-8">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col md:flex-row items-center justify-between gap-4 text-center md:text-left">
          <div className="flex flex-wrap items-center justify-center md:justify-start gap-x-2 gap-y-1">
            <span className="font-bold text-slate-800 whitespace-nowrap">Lingua Optima</span>
            <span className="text-slate-400 hidden sm:inline">·</span>
            <span className="text-xs text-slate-500">
              Zero-retention OCR & Adaptive AI English Mastery
            </span>
          </div>

          <div className="flex flex-wrap items-center justify-center gap-x-4 lg:gap-x-5 gap-y-2 text-xs sm:text-[13px] text-slate-500">
            <a
              href="/presentation.html"
              target="_blank"
              rel="noopener noreferrer"
              className="hover:text-primary font-semibold transition whitespace-nowrap"
            >
              Presentation
            </a>
            <Link to="/privacy" className="hover:text-primary transition whitespace-nowrap">
              Privacy Policy
            </Link>
            <Link to="/terms" className="hover:text-primary transition whitespace-nowrap">
              Terms of Service
            </Link>
            <Link to="/help" className="hover:text-primary transition whitespace-nowrap">
              Help Center
            </Link>
            <Link to="/subscription" className="hover:text-primary transition whitespace-nowrap">
              Pricing
            </Link>
          </div>

          <div className="text-xs text-slate-400 whitespace-nowrap">
            © {new Date().getFullYear()} Maksim Manastyrski. All rights reserved.
          </div>
        </div>
      </div>
    </footer>
  );
};
