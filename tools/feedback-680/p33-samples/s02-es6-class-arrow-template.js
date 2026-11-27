class Animal {
  constructor(name) { this.name = name; }
  get label() { return `Animal(${this.name})`; }
  static create(name) { return new Animal(name); }
  speak() { return `${this.name} makes a sound`; }
}
class Dog extends Animal { speak() { return super.speak() + ' (woof)'; } }
const square = x => x * x;
const sum = (...nums) => nums.reduce((a, b) => a + b, 0);
const { name, list: [first, ...rest] = [] } = { name: 'n', list: [1, 2, 3] };
const merged = { ...{ a: 1 }, b: 2 };
const arr = [...rest, ...[4, 5]];
let tpl = `line1
line2 ${square(2)} and ${`nested ${sum(1, 2)}`}`;
for (const [k, v] of Object.entries(merged)) { console.log(k, v); }
const key = 'dyn';
const o = { [key]: 1, method() { return this[key]; }, ['x' + 1]: 2 };
