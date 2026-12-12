import "./styles/app.css";
import "./hooks/useTheme"; // applies the saved theme before first render
import { createRoot } from "react-dom/client";
import { App } from "./app/App";

createRoot(document.getElementById("root")!).render(<App />);
