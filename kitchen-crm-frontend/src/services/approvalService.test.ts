import { describe, expect, it } from 'vitest';
import { publicApiBaseUrl } from './approvalService';

describe('publicApiBaseUrl (customer signing page)', () => {
  it('uses the API host in production', () => {
    expect(publicApiBaseUrl(undefined, 'https://app.thehochkitchen.com/api/v1')).toBe('https://app.thehochkitchen.com');
    expect(publicApiBaseUrl('', 'https://app.thehochkitchen.com/api/v1/')).toBe('https://app.thehochkitchen.com');
  });

  it('never points a built app at localhost when the API address is set', () => {
    expect(publicApiBaseUrl(undefined, 'http://157.173.114.116/api/v1')).not.toContain('localhost');
  });

  it('a relative API address gives same-origin requests', () => {
    expect(publicApiBaseUrl(undefined, '/api/v1')).toBe('');
  });

  it('an explicit public address still wins', () => {
    expect(publicApiBaseUrl('https://other.example', 'https://app.thehochkitchen.com/api/v1')).toBe('https://other.example');
  });

  it('local development keeps the backend on 8080', () => {
    expect(publicApiBaseUrl(undefined, undefined)).toBe('http://localhost:8080');
    expect(publicApiBaseUrl(undefined, 'http://localhost:8080/api/v1')).toBe('http://localhost:8080');
  });
});
