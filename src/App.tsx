import React, { useEffect, useRef, useState } from 'react';
import { CheckCircle2, FileArchive, FileCode2, Loader2, UploadCloud } from 'lucide-react';

interface UploadResult {
  fileCount: number;
  files: string[];
}

export default function App() {
  const [dragging, setDragging] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<UploadResult | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    fetch('/api/upload-status')
      .then((res) => res.json())
      .then((data) => {
        if (data.uploaded) {
          setResult({ fileCount: data.fileCount, files: data.files });
        }
      })
      .catch(() => {});
  }, []);

  const handleFile = async (file: File) => {
    setError(null);
    if (!file.name.toLowerCase().endsWith('.zip')) {
      setError('يرجى اختيار ملف بصيغة .zip فقط.');
      return;
    }

    setUploading(true);
    try {
      const buffer = await file.arrayBuffer();
      const res = await fetch('/api/upload-zip', {
        method: 'POST',
        headers: { 'Content-Type': 'application/octet-stream' },
        body: buffer,
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'حدث خطأ أثناء رفع الملف.');
      }
      setResult({ fileCount: data.fileCount, files: data.files });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'تعذر رفع الملف.');
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex items-center justify-center p-6">
      <div className="w-full max-w-xl bg-slate-900 border border-slate-800 rounded-2xl p-8 shadow-2xl">
        <div className="flex items-center gap-3 mb-3">
          <div className="w-11 h-11 rounded-xl bg-indigo-500/15 border border-indigo-500/30 flex items-center justify-center text-indigo-400">
            <FileArchive className="w-6 h-6" />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-white">استيراد مشروع ZIP</h1>
            <p className="text-sm text-slate-400">
              ارفع ملف المشروع هنا مباشرة لفك ضغطه وتشغيله في المعاينة
            </p>
          </div>
        </div>

        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            const file = e.dataTransfer.files?.[0];
            if (file) handleFile(file);
          }}
          onClick={() => !uploading && inputRef.current?.click()}
          className={`mt-6 border-2 border-dashed rounded-xl p-10 text-center cursor-pointer transition-colors ${
            dragging
              ? 'border-indigo-400 bg-indigo-500/10'
              : 'border-slate-700 hover:border-slate-500 bg-slate-950/50'
          }`}
        >
          <input
            ref={inputRef}
            type="file"
            accept=".zip,application/zip"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) handleFile(file);
            }}
          />

          {uploading ? (
            <div className="flex flex-col items-center gap-3">
              <Loader2 className="w-10 h-10 text-indigo-400 animate-spin" />
              <p className="text-sm font-medium text-slate-200">جاري رفع وفك ضغط الملف...</p>
            </div>
          ) : (
            <div className="flex flex-col items-center gap-3">
              <UploadCloud className="w-10 h-10 text-indigo-400" />
              <div>
                <p className="text-base font-medium text-slate-100">
                  اسحب ملف <span dir="ltr">.zip</span> وأفلته هنا
                </p>
                <p className="text-xs text-slate-400 mt-1">أو اضغط لاختيار الملف من جهازك (حتى 50 ميجابايت)</p>
              </div>
            </div>
          )}
        </div>

        {error && (
          <div className="mt-4 rounded-xl bg-red-500/10 border border-red-500/30 px-4 py-3 text-sm text-red-300">
            {error}
          </div>
        )}

        {result && (
          <div className="mt-6 rounded-xl bg-emerald-500/10 border border-emerald-500/30 p-4">
            <div className="flex items-center gap-2 text-emerald-300 font-medium">
              <CheckCircle2 className="w-5 h-5 shrink-0" />
              <span>تم استلام وفك ضغط {result.fileCount} ملفاً بنجاح</span>
            </div>
            <p className="text-sm text-slate-200 mt-2">
              اكتب لي الآن في الدردشة: <strong className="text-white">«تم الرفع»</strong> وسأقوم بتشغيل مشروعك في المعاينة فوراً.
            </p>
            <div className="mt-3 max-h-44 overflow-y-auto rounded-lg bg-slate-950/70 border border-slate-800 p-3 space-y-1">
              {result.files.map((f) => (
                <div key={f} className="flex items-center gap-2 text-xs text-slate-300 font-mono" dir="ltr">
                  <FileCode2 className="w-3.5 h-3.5 text-slate-500 shrink-0" />
                  <span className="truncate">{f}</span>
                </div>
              ))}
              {result.fileCount > result.files.length && (
                <div className="text-xs text-slate-500 pt-1">
                  + {result.fileCount - result.files.length} ملفات أخرى...
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
