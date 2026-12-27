import React, { useState } from 'react';
import { POIItem, POICategoryId, LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import {
  Fuel,
  Utensils,
  ShoppingCart,
  Pill,
  Cross,
  CircleParking,
  Hotel,
  Coffee,
  Banknote,
  Search,
  X,
  Navigation,
  Zap,
} from 'lucide-react';

interface PoiModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSelectDestination: (poi: POIItem) => void;
  language: LanguageCode;
  pois: POIItem[];
  onSearch: (category?: POICategoryId, query?: string) => void;
  activeCategory?: POICategoryId;
}

export const PoiModal: React.FC<PoiModalProps> = ({
  isOpen,
  onClose,
  onSelectDestination,
  language,
  pois,
  onSearch,
  activeCategory,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const t = translations[language];

  if (!isOpen) return null;

  const categories: { id: POICategoryId; icon: React.ReactNode; color: string }[] = [
    { id: 'fuel', icon: <Fuel className="w-5 h-5" />, color: 'bg-amber-600' },
    { id: 'charging', icon: <Zap className="w-5 h-5" />, color: 'bg-teal-500' },
    { id: 'restaurant', icon: <Utensils className="w-5 h-5" />, color: 'bg-orange-600' },
    { id: 'cafe', icon: <Coffee className="w-5 h-5" />, color: 'bg-amber-700' },
    { id: 'supermarket', icon: <ShoppingCart className="w-5 h-5" />, color: 'bg-emerald-600' },
    { id: 'pharmacy', icon: <Pill className="w-5 h-5" />, color: 'bg-pink-600' },
    { id: 'hospital', icon: <Cross className="w-5 h-5" />, color: 'bg-rose-600' },
    { id: 'parking', icon: <CircleParking className="w-5 h-5" />, color: 'bg-blue-600' },
    { id: 'atm', icon: <Banknote className="w-5 h-5" />, color: 'bg-cyan-600' },
    { id: 'hotel', icon: <Hotel className="w-5 h-5" />, color: 'bg-purple-600' },
  ];

  const handleCategoryClick = (catId: POICategoryId) => {
    onSearch(catId, searchQuery);
  };

  const handleQuerySubmit = (e: React.FormEvent) => {
    e.preventDefault();
    onSearch(activeCategory, searchQuery);
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-6 border-b border-slate-800 flex items-center justify-between">
          <h2 className="text-xl md:text-2xl font-bold text-white flex items-center gap-2">
            <Search className="w-6 h-6 text-sky-400" />
            <span>{t.poiTitle}</span>
          </h2>
          <button
            onClick={onClose}
            className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-6 h-6" />
          </button>
        </div>

        {/* Search Bar */}
        <form onSubmit={handleQuerySubmit} className="p-4 border-b border-slate-800 flex gap-2">
          <div className="relative flex-1">
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t.searchPlaceholder}
              className="w-full bg-slate-800/80 border border-slate-700 rounded-xl px-4 py-3 text-white placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-sky-500 text-sm md:text-base"
            />
          </div>
          <button
            type="submit"
            className="px-5 py-3 bg-sky-600 hover:bg-sky-500 text-white font-bold rounded-xl flex items-center gap-2 shrink-0 transition-colors"
          >
            <Search className="w-5 h-5" />
            <span className="hidden sm:inline">بحث</span>
          </button>
        </form>

        {/* POI Categories Horizontal Bar */}
        <div className="p-4 border-b border-slate-800 overflow-x-auto no-scrollbar flex gap-2">
          {categories.map((cat) => {
            const isSelected = activeCategory === cat.id;
            return (
              <button
                key={cat.id}
                onClick={() => handleCategoryClick(cat.id)}
                className={`px-3.5 py-2.5 rounded-xl font-medium text-xs md:text-sm whitespace-nowrap flex items-center gap-2 shrink-0 transition-all ${
                  isSelected
                    ? `${cat.color} text-white shadow-lg shadow-sky-900/40 ring-2 ring-white/30`
                    : 'bg-slate-800 hover:bg-slate-700 text-slate-300'
                }`}
              >
                {cat.icon}
                <span>{t.poiCategories[cat.id]}</span>
              </button>
            );
          })}
        </div>

        {/* Results List */}
        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {pois.length === 0 ? (
            <div className="text-center py-12 text-slate-400">
              <Search className="w-12 h-12 mx-auto mb-3 opacity-30" />
              <p className="text-base font-medium">لم يتم العثور على أماكن في هذه المنطقة</p>
            </div>
          ) : (
            pois.map((poi) => (
              <div
                key={poi.id}
                className="bg-slate-800/60 hover:bg-slate-800 border border-slate-750 p-4 rounded-2xl flex items-center justify-between gap-4 transition-colors"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <h3 className="text-base md:text-lg font-bold text-white truncate">{poi.name}</h3>
                    {poi.isOpen && (
                      <span className="text-[10px] bg-emerald-500/20 text-emerald-400 px-2 py-0.5 rounded-full font-bold">
                        مفتوح
                      </span>
                    )}
                  </div>
                  <p className="text-xs md:text-sm text-slate-400 truncate mt-0.5">{poi.address || 'عنوان متاح'}</p>
                  <p className="text-xs text-sky-400 font-bold mt-1 tabular-nums">
                    {t.distanceAway}{' '}
                    {poi.distanceMeters && poi.distanceMeters < 1000
                      ? `${poi.distanceMeters} ${t.meters}`
                      : `${((poi.distanceMeters || 0) / 1000).toFixed(1)} ${t.km}`}
                  </p>
                </div>

                <button
                  onClick={() => {
                    onSelectDestination(poi);
                    onClose();
                  }}
                  className="px-4 py-2.5 bg-emerald-600 hover:bg-emerald-500 text-white font-bold rounded-xl flex items-center gap-2 text-sm shrink-0 shadow-lg shadow-emerald-900/30 transition-all active:scale-95"
                >
                  <Navigation className="w-4 h-4" />
                  <span>{t.navigateHere}</span>
                </button>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
