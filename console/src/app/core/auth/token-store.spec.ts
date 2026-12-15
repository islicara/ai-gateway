import { TestBed } from '@angular/core/testing';
import { TokenStore } from './token-store';

describe('TokenStore', () => {
  it('starts without a token', () => {
    const store = TestBed.inject(TokenStore);
    expect(store.token()).toBeNull();
    expect(store.authenticated()).toBe(false);
  });

  it('holds the token in memory and clears it', () => {
    const store = TestBed.inject(TokenStore);
    store.set('secret');
    expect(store.token()).toBe('secret');
    expect(store.authenticated()).toBe(true);
    store.clear();
    expect(store.token()).toBeNull();
    expect(store.authenticated()).toBe(false);
  });

  it('never writes the token to browser storage', () => {
    const store = TestBed.inject(TokenStore);
    store.set('secret');
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });
});
