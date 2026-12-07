import type { Metadata } from "next";
import "./globals.css";
import SessionProvider from "../components/SessionProvider";

export const metadata: Metadata = {
  title: "WorkforceConnect",
  description: "Hourly workforce availability, matching and scheduling"
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <html lang="en"><body><SessionProvider>{children}</SessionProvider></body></html>;
}
