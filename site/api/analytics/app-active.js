const { addUnique, validEventDay } = require("../_analytics-store");

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") { res.statusCode = 405; return res.end(); }
  try {
    const { day, visitor } = req.body || {};
    if (!validEventDay(day) || !/^[a-f0-9]{32}$/.test(visitor || "")) {
      res.statusCode = 400; return res.end();
    }
    await addUnique("app-active", day, visitor);
    res.statusCode = 204; res.end();
  } catch (_) { res.statusCode = 503; res.end(); }
};
