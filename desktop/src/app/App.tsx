import { useEffect, useState } from "react";
import { Shell, type Route } from "../layouts/Shell";
import { useRuntime } from "../hooks/useRuntime";
import { useTheme } from "../hooks/useTheme";
import { Home } from "../pages/Home";
import { Devices, Help, ModulePage, Settings } from "../pages/Other";

function readRoute(): Route {
  const r = location.hash.replace(/^#\/?/, "");
  return (r === "" ? "home" : r) as Route;
}

export function App() {
  const [route, setRoute] = useState<Route>(readRoute);
  const data = useRuntime();
  const theme = useTheme();
  useEffect(() => {
    const on = () => setRoute(readRoute());
    addEventListener("hashchange", on);
    return () => removeEventListener("hashchange", on);
  }, []);

  let page;
  if (route === "home") page = <Home data={data} />;
  else if (route === "devices") page = <Devices data={data} />;
  else if (route === "settings") page = <Settings theme={theme.pref} setTheme={theme.set} />;
  else if (route === "help") page = <Help />;
  else if (route.startsWith("module/")) page = <ModulePage id={route.slice(7)} data={data} />;
  else page = <Home data={data} />;

  return <Shell route={route} runtime={data.state}>{page}</Shell>;
}
