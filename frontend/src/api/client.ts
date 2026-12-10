import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';
import type { ProblemDetail } from './types';

export class ApiError extends Error {
  readonly status: number;
  readonly detail: string;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, detail: string, fieldErrors: Record<string, string> = {}) {
    super(detail);
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail;
    this.fieldErrors = fieldErrors;
  }
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
let cachedCsrfToken: string | null = null;

function readCookie(name: string): string | null {
  if (typeof document === 'undefined') return null;
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = document.cookie.match(new RegExp(`(?:^|; )${escaped}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

export async function ensureCsrfToken(): Promise<string | null> {
  const fromCookie = readCookie('XSRF-TOKEN');
  if (fromCookie) {
    cachedCsrfToken = fromCookie;
    return fromCookie;
  }
  if (cachedCsrfToken) return cachedCsrfToken;

  const response = await fetch('/api/auth/csrf', {
    method: 'GET',
    credentials: 'include',
  });
  const fromHeader = response.headers.get('X-XSRF-TOKEN');
  const refreshedCookie = readCookie('XSRF-TOKEN');
  cachedCsrfToken = refreshedCookie ?? fromHeader;
  return cachedCsrfToken;
}

const csrfMiddleware: Middleware = {
  async onRequest({ request }) {
    if (MUTATING_METHODS.has(request.method.toUpperCase())) {
      const token = await ensureCsrfToken();
      if (token) {
        request.headers.set('X-XSRF-TOKEN', token);
      }
    }
    return request;
  },
  async onResponse({ response }) {
    const headerToken = response.headers.get('X-XSRF-TOKEN');
    if (headerToken) {
      cachedCsrfToken = headerToken;
    }
    return response;
  },
};

export const apiClient = createClient<paths>({
  baseUrl: '',
  credentials: 'include',
});

apiClient.use(csrfMiddleware);

export function toApiError(error: unknown, response: Response): ApiError {
  const problem = (error && typeof error === 'object' ? error : {}) as ProblemDetail;
  const status = problem.status ?? response.status;
  const detail =
    problem.detail ??
    (status === 401
      ? 'Bejelentkezés szükséges.'
      : status === 403
        ? 'Nincs jogosultságod ehhez a művelethez.'
        : status === 404
          ? 'A keresett elem nem található.'
          : 'Váratlan hiba történt.');
  return new ApiError(status, detail, problem.fieldErrors ?? {});
}

export function unwrap<T>(result: {
  data?: unknown;
  error?: unknown;
  response: Response;
}): T {
  if (!result.response.ok || result.error !== undefined) {
    throw toApiError(result.error, result.response);
  }
  return result.data as T;
}

export function unwrapVoid(result: { error?: unknown; response: Response }): void {
  if (!result.response.ok || result.error !== undefined) {
    throw toApiError(result.error, result.response);
  }
}

export async function uploadRecipeImage(recipeId: number, file: File): Promise<{ imageUrl: string }> {
  const token = await ensureCsrfToken();
  const formData = new FormData();
  formData.append('file', file);

  const response = await fetch(`/api/recipes/${recipeId}/image`, {
    method: 'POST',
    credentials: 'include',
    headers: token ? { 'X-XSRF-TOKEN': token } : undefined,
    body: formData,
  });

  const headerToken = response.headers.get('X-XSRF-TOKEN');
  if (headerToken) cachedCsrfToken = headerToken;

  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw toApiError(body, response);
  }
  return (await response.json()) as { imageUrl: string };
}
