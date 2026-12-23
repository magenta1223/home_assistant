import { HttpError, send } from './http';

/** The scripts and styles [page] loads; a new build of the web app gives them new names. */
export function bundlesOf(page: Document): string {
  const bundles = page.querySelectorAll('script[src^="/app/"], link[rel="stylesheet"][href^="/app/"]');
  return [...bundles].map((bundle) => bundle.getAttribute('src') ?? bundle.getAttribute('href')).join();
}

/** The bundles the server serves now, which differ from those of a page opened before the last deploy. */
export async function findDeployedBundles(signal?: AbortSignal): Promise<string> {
  const response = await send('/login', { signal });
  if (!response.ok) throw new HttpError(response.status);
  return bundlesOf(new DOMParser().parseFromString(await response.text(), 'text/html'));
}
