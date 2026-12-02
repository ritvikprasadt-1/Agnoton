import { BudgetGate } from "../worker.mjs";

export function memoryBudget() {
  const stores = new Map();
  return {
    idFromName: name => name,
    get(day) {
      if (!stores.has(day)) {
        const entries = new Map();
        const tx = {
          get(keys) {
            return Array.isArray(keys) ? new Map(keys.map(key => [key, entries.get(key)])) : entries.get(keys);
          },
          put(key, value) {
            if (typeof key === "string") entries.set(key, value);
            else for (const [name, item] of Object.entries(key)) entries.set(name, item);
          },
        };
        let queue = Promise.resolve();
        const storage = {
          transaction(step) {
            const result = queue.then(() => step(tx));
            queue = result.catch(() => {});
            return result;
          },
        };
        const gate = new BudgetGate({ storage });
        stores.set(day, { fetch: (url, options) => gate.fetch(new Request(url, options)) });
      }
      return stores.get(day);
    },
  };
}
