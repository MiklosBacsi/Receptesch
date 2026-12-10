import { useEffect, useId, useRef, useState } from 'react';
import mermaid from 'mermaid';
import {
  AlertCircle,
  Check,
  Copy,
  Download,
  RotateCcw,
  ZoomIn,
  ZoomOut,
} from 'lucide-react';

let mermaidInitialized = false;

function ensureMermaidInit() {
  if (mermaidInitialized) return;
  mermaid.initialize({
    startOnLoad: false,
    securityLevel: 'strict',
    theme: 'base',
    flowchart: {
      curve: 'basis',
      htmlLabels: true,
      padding: 14,
      nodeSpacing: 36,
      rankSpacing: 46,
    },
    themeVariables: {
      fontFamily: 'Inter, system-ui, -apple-system, sans-serif',
      fontSize: '14px',
      primaryColor: '#ffffff',
      primaryBorderColor: '#475569',
      primaryTextColor: '#0f172a',
      lineColor: '#64748b',
      secondaryColor: '#f1f5f9',
      tertiaryColor: '#eff6ff',
    },
  });
  mermaidInitialized = true;
}

interface MermaidRendererProps {
  code: string;
  title?: string;
  /** Optional click handler when a node named `S<number>` is clicked */
  onStepNodeClick?: (stepNumber: number) => void;
  showCodeToggle?: boolean;
  emptyMessage?: string;
}

export function MermaidRenderer({
  code,
  title = 'Recept folyamatábra',
  onStepNodeClick,
  showCodeToggle = true,
  emptyMessage = 'Adj hozzá legalább egy lépést a folyamatábra megjelenítéséhez.',
}: MermaidRendererProps) {
  const reactId = useId().replace(/[^a-zA-Z0-9]/g, '');
  const renderCountRef = useRef(0);
  const containerRef = useRef<HTMLDivElement>(null);

  const [svg, setSvg] = useState<string>('');
  const [error, setError] = useState<string | null>(null);
  const [zoom, setZoom] = useState<number>(1);
  const [copied, setCopied] = useState(false);
  const [showRaw, setShowRaw] = useState(false);

  useEffect(() => {
    ensureMermaidInit();
    let cancelled = false;
    const trimmed = code.trim();

    if (!trimmed) {
      setSvg('');
      setError(null);
      return;
    }

    const renderId = `mmd-${reactId}-${++renderCountRef.current}`;

    (async () => {
      try {
        await mermaid.parse(trimmed);
        const { svg: renderedSvg } = await mermaid.render(renderId, trimmed);
        if (!cancelled) {
          setSvg(renderedSvg);
          setError(null);
        }
      } catch (err) {
        document.getElementById(`d${renderId}`)?.remove();
        document.getElementById(renderId)?.remove();

        const message =
          err instanceof Error
            ? err.message
            : typeof err === 'string'
              ? err
              : 'Nem sikerült kirajzolni a folyamatábrát.';

        if (!cancelled) {
          setError(message);
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [code, reactId]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container || !onStepNodeClick || !svg) return;

    const nodes = container.querySelectorAll<SVGGElement>('g.node');
    const cleanups: Array<() => void> = [];

    nodes.forEach((nodeEl) => {
      const dataId = nodeEl.getAttribute('data-id') ?? '';
      const idAttr = nodeEl.getAttribute('id') ?? '';
      const match = dataId.match(/^S?(\d+)$/) ?? idAttr.match(/flowchart-S?(\d+)-\d+/);
      if (!match) return;

      const stepNumber = Number(match[1]);
      nodeEl.style.cursor = 'pointer';
      nodeEl.classList.add('mermaid-clickable-node');

      const handler = () => onStepNodeClick(stepNumber);
      nodeEl.addEventListener('click', handler);
      cleanups.push(() => nodeEl.removeEventListener('click', handler));
    });

    return () => {
      cleanups.forEach((fn) => fn());
    };
  }, [svg, onStepNodeClick]);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      // Ignore clipboard failures
    }
  };

  const handleDownloadSvg = () => {
    if (!svg) return;
    const blob = new Blob([svg], { type: 'image/svg+xml;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'recept-folyamatabra.svg';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="mermaid-card">
      <div className="mermaid-card-header">
        <div className="mermaid-card-title">{title}</div>
        <div className="mermaid-toolbar">
          {showCodeToggle && code.trim() && (
            <button
              type="button"
              className={`btn-xs ${showRaw ? 'btn-xs-active' : ''}`}
              onClick={() => setShowRaw((v) => !v)}
            >
              {showRaw ? 'Kód elrejtése' : 'Mermaid kód'}
            </button>
          )}
          <button
            type="button"
            className="btn-xs"
            onClick={() => setZoom((z) => Math.max(0.5, +(z - 0.15).toFixed(2)))}
            title="Kicsinyítés"
          >
            <ZoomOut size={14} />
          </button>
          <span className="zoom-label">{Math.round(zoom * 100)}%</span>
          <button
            type="button"
            className="btn-xs"
            onClick={() => setZoom((z) => Math.min(2, +(z + 0.15).toFixed(2)))}
            title="Nagyítás"
          >
            <ZoomIn size={14} />
          </button>
          <button
            type="button"
            className="btn-xs"
            onClick={() => setZoom(1)}
            title="Alapértelmezett nagyítás"
          >
            <RotateCcw size={13} />
          </button>
          <button
            type="button"
            className="btn-xs"
            onClick={handleCopy}
            disabled={!code.trim()}
            title="Mermaid forráskód másolása"
          >
            {copied ? <Check size={14} /> : <Copy size={14} />}
          </button>
          <button
            type="button"
            className="btn-xs"
            onClick={handleDownloadSvg}
            disabled={!svg}
            title="SVG letöltése"
          >
            <Download size={14} />
          </button>
        </div>
      </div>

      {showRaw && (
        <pre className="generated-code-block">
          <code>{code}</code>
        </pre>
      )}

      {error && (
        <div className="alert alert-error" role="alert">
          <AlertCircle size={15} /> {error}
        </div>
      )}

      <div className="mermaid-canvas">
        {!code.trim() ? (
          <div className="muted-sm">{emptyMessage}</div>
        ) : (
          <div
            ref={containerRef}
            className="mermaid-svg-wrap"
            style={{ transform: `scale(${zoom})`, transformOrigin: 'top center' }}
            dangerouslySetInnerHTML={{ __html: svg }}
          />
        )}
      </div>
    </div>
  );
}
