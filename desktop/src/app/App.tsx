import { useEffect, useState } from "react";
import { Shell, type Route } from "../layouts/Shell";
import { useRuntime } from "../hooks/useRuntime";
import { useTheme } from "../hooks/useTheme";
import { on } from "../services/runtime";
import { Home } from "../pages/Home";
import { Devices } from "../pages/Devices";
import { Apps } from "../pages/Apps";
import { Macros } from "../pages/Macros";
import { Help, Settings } from "../pages/Settings";

const ROUTES: Route[] = ["home", "devices", "apps", "macros", "settings", "help"];

function readHash(): { route: Route; pair: boolean } {
  const [path, query] = location.hash.replace(/^#\/?/, "").split("?");
  return { route: (ROUTES as string[]).includes(path) ? (path as Route) : "home", pair: query === "pair" };
}

export function App() {
  const [loc, setLoc] = useState(readHash);
  const rt = useRuntime();
  const theme = useTheme();
  useEffect(() => {
    const onHash = () => setLoc(readHash());
    addEventListener("hashchange", onHash);
    const unsub = on<string>("zentra-navigate", (to) => { if (to === "pair") location.hash = "#/devices?pair"; });
    return () => { removeEventListener("hashchange", onHash); unsub.then((u) => u()); };
  }, []);

  let page;
  switch (loc.route) {
    case "devices": page = <Devices rt={rt} startPairing={loc.pair} onPairingClosed={() => { if (loc.pair) location.hash = "#/devices"; }} />; break;
    case "apps": page = <Apps rt={rt} />; break;
    case "macros": page = <Macros rt={rt} />; break;
    case "settings": page = <Settings rt={rt} theme={theme.pref} setTheme={theme.set} />; break;
    case "help": page = <Help />; break;
    default: page = <Home rt={rt} />;
  }
  return <Shell route={loc.route} status={rt.status} available={rt.available}>{page}</Shell>;
}
