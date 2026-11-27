class Counter {
  #count = 0;
  static #instances = 0;
  static { Counter.#instances = 0; }
  constructor() { Counter.#instances++; }
  #log(msg) { console.log(msg); }
  inc() { this.#count++; this.#log(this.#count); return this; }
  get value() { return this.#count; }
  static has(o) { return #count in o; }
}
new Counter().inc().inc();
