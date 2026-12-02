const scenes = {
  orbit: [
    '{"op":"add","id":"orbit","tag":"circle","attrs":{"cx":160,"cy":96,"r":65,"fill":"none","stroke":"#526f5b"}}',
    '{"op":"add","id":"star","tag":"circle","attrs":{"cx":160,"cy":96,"r":17,"fill":"#ebba75"}}',
    '{"op":"add","id":"planet","tag":"circle","attrs":{"cx":225,"cy":96,"r":8,"fill":"#9cfab3"}}',
    '{"op":"add","id":"label","tag":"text","attrs":{"x":22,"y":183,"fill":"#ecf6ee"},"text":"Circular orbit"}',
    '{"op":"animate","id":"planet","kind":"rotate","from":0,"to":360,"cx":160,"cy":96,"duration":3600}',
  ].join("\n"),
  timeline: [
    '{"op":"add","id":"track","tag":"line","attrs":{"x1":52,"y1":95,"x2":268,"y2":95,"stroke":"#526f5b","stroke-width":2}}',
    '{"op":"add","id":"start","tag":"text","attrs":{"x":37,"y":132,"fill":"#ecf6ee"},"text":"Start"}',
    '{"op":"add","id":"checkpoint","tag":"text","attrs":{"x":122,"y":132,"fill":"#ecf6ee"},"text":"Checkpoint"}',
    '{"op":"add","id":"finish","tag":"text","attrs":{"x":247,"y":132,"fill":"#ecf6ee"},"text":"Finish"}',
    '{"op":"add","id":"dot","tag":"circle","attrs":{"cx":52,"cy":95,"r":8,"fill":"#9cfab3"}}',
    '{"op":"animate","id":"dot","kind":"translateX","from":0,"to":216,"duration":3000}',
  ].join("\n"),
  graph: [
    '{"op":"add","id":"x","tag":"line","attrs":{"x1":36,"y1":162,"x2":280,"y2":162,"stroke":"#526f5b"}}',
    '{"op":"add","id":"y","tag":"line","attrs":{"x1":52,"y1":34,"x2":52,"y2":176,"stroke":"#526f5b"}}',
    '{"op":"add","id":"function","tag":"line","attrs":{"x1":52,"y1":151,"x2":268,"y2":53,"stroke":"#9cfab3","stroke-width":2}}',
    '{"op":"add","id":"caption","tag":"text","attrs":{"x":198,"y":118,"fill":"#ecf6ee"},"text":"Linear growth"}',
    '{"op":"add","id":"point","tag":"circle","attrs":{"cx":52,"cy":151,"r":5,"fill":"#ebba75"}}',
    '{"op":"animate","id":"point","kind":"translate","from":0,"to":216,"y":-98,"duration":2700}',
  ].join("\n"),
};
