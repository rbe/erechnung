export class ContractError extends Error {
  readonly failures: string[];
  constructor(failures: string[]);
}

export function validateRequest(path: string, method: string, body: unknown): void;

export function validateResponse(path: string, method: string, status: number, body: unknown): void;

export function requestFailures(path: string, method: string, body: unknown): string[];

export function responseFailures(path: string, method: string, status: number, body: unknown): string[];
