const entry = (id, title, prompt, article, chapters) => ({
  id, title, prompt, chapters,
  source: { label: "Wikipedia · " + article.replaceAll("_", " "), url: "https://en.wikipedia.org/wiki/" + article },
});
const diagram = (labels, edges) => ({ labels, edges });
const two = (a, b) => diagram([a, b], [[0, 1]]);
const three = (a, b, c) => diagram([a, b, c], [[0, 1], [1, 2]]);

export const library = [
  entry("orbit", "How satellites stay in orbit", "How do satellites stay in orbit?", "Orbit", [
    ["Gravity bends the path", "Earth pulls a satellite toward its centre. The satellite keeps moving sideways as gravity turns its path.", "orbit"],
    ["Falling around Earth", "With enough sideways speed, the surface curves away beneath the falling satellite. In a circular orbit its distance from Earth stays constant.", "ray"],
    ["Speed changes the orbit", "A change in speed usually changes the shape of the orbit. Launches need altitude and sideways speed.", "timeline", { labels: ["Launch", "Climb", "Orbit"] }],
  ]),
  entry("black-hole", "Near a black hole", "What happens near a black hole?", "Black_hole", [
    ["The event horizon", "The event horizon is the boundary beyond which light cannot reach a distant observer.", "orbit"],
    ["Matter can glow outside", "Gas outside the horizon can heat up and shine as it moves around the black hole. Light from that gas can still escape.", "wave"],
    ["How we find them", "Scientists infer black holes from signals such as the motion of nearby stars, glowing gas, or gravitational waves.", "flowchart", three("Moving stars", "Hot gas", "Gravitational waves")],
  ]),
  entry("photosynthesis", "Photosynthesis", "How do plants use sunlight?", "Photosynthesis", [
    ["Light is captured", "Plants use pigments such as chlorophyll to capture energy from light.", "ray"],
    ["Carbon becomes sugar", "Energy captured from light helps build sugars from carbon dioxide. Water supplies electrons and oxygen is released.", "flowchart", three("Light and water", "Carbon dioxide", "Sugar and oxygen")],
    ["A simplified balance", "The simplified net equation uses six carbon dioxide molecules and six water molecules to make glucose and six oxygen molecules.", "math", { formula: "6\\mathrm{CO}_2+6\\mathrm{H}_2\\mathrm{O}\\to\\mathrm{C}_6\\mathrm{H}_{12}\\mathrm{O}_6+6\\mathrm{O}_2" }],
  ]),
  entry("waves", "Wave diffraction", "Why do waves bend around obstacles?", "Diffraction", [
    ["A wave meets a gap", "Diffraction is the spreading of a wave past obstacles or through openings.", "wave"],
    ["The gap matters", "Spreading is more pronounced when the opening is close to the wavelength in size.", "flowchart", two("Gap near wavelength", "More spreading")],
    ["Light can diffract", "Light forms diffraction patterns when it passes through narrow slits or around small structures.", "ray"],
  ]),
  entry("eclipse", "Solar and lunar eclipses", "How do eclipses work?", "Eclipse", [
    ["Three objects line up", "An eclipse occurs when one body moves into the shadow cast by another, or blocks it from an observer's view.", "flowchart", three("Light source", "Blocking body", "Shadow")],
    ["Solar eclipse", "During a solar eclipse, the Moon passes between the Sun and Earth and blocks some or all of the Sun for observers in its shadow.", "flowchart", three("Sun", "Moon", "Earth")],
    ["Lunar eclipse", "During a lunar eclipse, Earth is between the Sun and Moon. The Moon moves through Earth's shadow.", "flowchart", three("Sun", "Earth", "Moon")],
  ]),
  entry("derivative", "The derivative", "What does a derivative measure?", "Derivative", [
    ["A rate of change", "A derivative gives the instantaneous rate of change of a function. On a graph it is the slope of the tangent.", "plot", { formula: "x^2", domain: [-4, 4] }],
    ["Look closer", "The slope between two nearby points approaches the tangent slope as the separation tends to zero, when the derivative exists.", "line-chart", { values: [2.7, 2.3, 2.1, 2.02, 2.002] }],
    ["Try x squared", "The derivative of x squared is two x. At x equal to three, the slope is six.", "math", { formula: "\\frac{\\mathrm{d}}{\\mathrm{d}x}x^2=2x,\\qquad f'(3)=6" }],
  ]),
  entry("primes", "Prime factorisation", "Break 60 into prime factors.", "Integer_factorization", [
    ["Find a small divisor", "Factorisation writes an integer as a product. Since sixty is even, divide by two.", "math", { formula: "60=2\\times30" }],
    ["Keep splitting", "Thirty is also even. Fifteen splits into three and five, which are both prime.", "flowchart", diagram(["60", "2", "30", "2", "15", "3", "5"], [[0,1],[0,2],[2,3],[2,4],[4,5],[4,6]])],
    ["Multiply to check", "Two times two times three times five returns sixty.", "math", { formula: "60=2^2\\times3\\times5" }],
  ]),
  entry("circuit", "A series circuit", "How does a simple series circuit work?", "Series_and_parallel_circuits", [
    ["One path", "In a series circuit the components share one path. The same current passes through each component.", "battery"],
    ["Resistance adds", "Two ideal resistors of two and four ohms in series have a total resistance of six ohms.", "resistor"],
    ["Check with Ohm's law", "A six-volt ideal source across six ohms gives one ampere of current.", "math", { formula: "I=V/R=6\\,\\mathrm{V}/6\\,\\Omega=1\\,\\mathrm{A}" }],
  ]),
  entry("water", "The water cycle", "Where does rain come from?", "Water_cycle", [
    ["Water enters the air", "Solar energy drives evaporation from water surfaces. Plants also release water vapour through transpiration.", "wave"],
    ["Cloud droplets form", "When moist air cools enough, water vapour can condense into droplets or deposit as ice.", "cloud"],
    ["Water returns", "Rain or snow returns water to the surface. It can run into rivers, soak into the ground, or evaporate again.", "flowchart", diagram(["Evaporation", "Clouds", "Precipitation", "Runoff"], [[0,1],[1,2],[2,3],[3,0]])],
  ]),
  entry("carbon", "A carbon atom", "What is inside a carbon atom?", "Carbon", [
    ["Six protons", "Carbon's atomic number is six. Every carbon atom has six protons in its nucleus.", "atom"],
    ["Isotopes differ", "Carbon twelve has six neutrons. Carbon fourteen has eight neutrons and is radioactive.", "bars", { labels: ["Carbon 12", "Carbon 14"], values: [6, 8] }],
    ["A neutral atom", "A neutral carbon atom has six electrons. Carbon can form a wide variety of chemical bonds.", "molecule"],
  ]),
  entry("mitosis", "Mitosis", "How does a cell divide by mitosis?", "Mitosis", [
    ["DNA copies first", "DNA is replicated during the S phase before mitosis. Each replicated chromosome has two sister chromatids.", "molecule"],
    ["Chromatids separate", "The chromosomes line up, and sister chromatids are pulled to opposite sides during anaphase.", "arrow"],
    ["Two new nuclei", "Mitosis separates chromosomes into two new nuclei. Cytokinesis can then divide the cell itself.", "flowchart", three("Chromosomes", "Two nuclei", "Cell division")],
  ]),
  entry("probability", "Two coin flips", "What is the chance of two heads in two coin flips?", "Independence_(probability_theory)", [
    ["Four possible outcomes", "Two independent flips of a fair coin have four equally likely ordered outcomes.", "grid", { labels: ["HH", "HT", "TH", "TT"] }],
    ["Only one succeeds", "Only heads followed by heads meets the requested event.", "pie", { values: [1, 3], labels: ["Two heads", "Other outcomes"] }],
    ["Multiply independent chances", "One half times one half is one quarter, or twenty-five percent.", "math", { formula: "\\frac12\\cdot\\frac12=\\frac14=25\\%" }],
  ]),
  entry("interest", "Compound interest", "Show how 100 grows at 5 percent for three years.", "Compound_interest", [
    ["Start with a balance", "In this example the starting balance is one hundred and the interest is five percent per year.", "badge", null, "Starting balance 100"],
    ["Interest earns interest", "Each year the new balance is one point zero five times the previous balance, assuming annual compounding.", "line-chart", { values: [100, 105, 110.25, 115.7625] }],
    ["The final balance", "One hundred times one point zero five cubed equals one hundred fifteen point seven six two five, or one hundred fifteen point seven six rounded to cents.", "math", { formula: "100(1.05)^3=115.7625" }],
  ]),
  entry("inflation", "An inflation example", "How is inflation calculated?", "Inflation", [
    ["Compare a basket", "A price index tracks a weighted basket. An inflation rate compares the index between two dates.", "bars", { labels: ["Earlier", "Later"], values: [100, 105] }],
    ["Use the starting index", "Subtract the starting index from the later index and divide by the starting index.", "math", { formula: "\\frac{105-100}{100}\\times100\\%=5\\%" }],
    ["Prices vary", "The index measures the basket overall. Prices of some items can fall while the overall index rises.", "line-chart", { values: [100, 103, 102, 105] }],
  ]),
  entry("market", "Supply and demand", "What happens where supply meets demand?", "Supply_and_demand", [
    ["Demand in a simple model", "A demand curve often slopes down, holding other factors fixed. Higher prices usually reduce quantity demanded.", "plot", { formula: "8-x", domain: [0, 8] }],
    ["Supply in a simple model", "A supply curve often slopes up. As the price rises, producers usually offer more under the model's assumptions.", "plot", { formula: "x", domain: [0, 8] }],
    ["Find the match", "The example curves meet at quantity four and price four. Real markets can depart from the simple model.", "math", { formula: "8-q=q\\quad\\Rightarrow\\quad q=4,\\ p=4" }],
  ]),
  entry("search", "Binary search", "How does binary search work?", "Binary_search", [
    ["Start sorted", "Binary search needs an ordered list. Check a middle element to decide which part still might contain the target.", "grid", { labels: ["2", "4", "6", "8", "10", "12"] }],
    ["Discard half", "If the target is greater than the middle value, keep the upper half. If it is smaller, keep the lower half.", "flowchart", diagram(["Middle", "Lower keys", "Higher keys"], [[0,1],[0,2]])],
    ["Repeat", "Each comparison shrinks the remaining interval. Searching a random-access list this way takes logarithmic time.", "code", null, "while interval is not empty:\n    check the middle item\n    keep the half that can contain the target"],
  ]),
  entry("recursion", "Recursion", "Explain recursion using factorial.", "Recursion_(computer_science)", [
    ["A smaller problem", "A recursive function calls itself with a smaller or simpler input.", "flowchart", three("factorial 3", "factorial 2", "factorial 1")],
    ["A base case", "The factorial definition can stop at zero because zero factorial is one.", "math", { formula: "0!=1" }],
    ["Build the result back up", "The calls return one, then two, then six. Each step multiplies by the current input.", "math", { formula: "3!=3\\times2\\times1=6" }],
  ]),
  entry("printing", "Movable-type printing", "Why did the printing press matter?", "Printing_press", [
    ["Reusable pieces", "Movable type uses individual reusable characters. Earlier movable-type traditions existed in East Asia.", "grid", { labels: ["A", "G", "N", "O", "T", "N"] }],
    ["Printing in Europe", "Johannes Gutenberg developed a movable-type printing system in Europe in the mid fifteenth century.", "book"],
    ["More copies", "Once a page was set, printers could make many impressions from the same type. This helped printed texts spread.", "flowchart", three("Set type", "Print copies", "Share texts")],
  ]),
  entry("moon", "Phases of the Moon", "Why does the Moon change shape?", "Lunar_phase", [
    ["Sunlight lights half", "Except during a lunar eclipse, the Sun illuminates roughly one half of the Moon.", "orbit"],
    ["Our view changes", "As the Moon goes round Earth, we see different amounts of its sunlit half.", "timeline", { labels: ["New", "First quarter", "Full"] }],
    ["Phases and shadows", "The usual phases are a change in viewing angle. Earth's shadow is involved during a lunar eclipse.", "flowchart", two("Viewing angle", "Visible sunlit part")],
  ]),
  entry("coordinates", "Latitude and longitude", "How does latitude differ from longitude?", "Geographic_coordinate_system", [
    ["Latitude", "Latitude measures angle north or south of the equator. Its range is ninety degrees south to ninety degrees north.", "globe"],
    ["Longitude", "Longitude measures angle east or west of the prime meridian.", "pin"],
    ["Use the pair", "A latitude and longitude pair identifies a location on a chosen geographic reference system.", "flowchart", two("Latitude and longitude", "Location")],
  ]),
];

function line(operation) { return JSON.stringify(operation); }

export function exampleLines(example) {
  const lines = example.chapters.flatMap(([title, note, kind, data, label], index) => {
    const visual = { kind, ...(data ? { data } : {}), ...(label ? { label } : {}) };
    const x = kind === "orbit" || kind === "atom" || kind === "globe" ? 302 : 146;
    const w = x === 302 ? 356 : 668;
    return [
      line({ v: 1, op: "scene", id: "chapter-" + (index + 1), title, sources: [example.source], durationMs: 11000 }),
      line({ op: "add", id: "subject", x, y: 64, w, h: 382, color: "#86F5B4", ...visual }),
      line({ op: "animate", id: "subject", property: "opacity", from: 0.35, to: 1, at: 0, durationMs: 850 }),
      line({ op: "narrate", text: note, at: 0, durationMs: 11000, highlight: "subject" }),
    ];
  });
  return [...lines, line({ op: "end" })];
}
