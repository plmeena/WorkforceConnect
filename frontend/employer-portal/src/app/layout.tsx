import type { Metadata } from "next";
import "./globals.css";
import SessionProvider from "../components/SessionProvider";
import LocalAssumeBanner from "../components/LocalAssumeBanner";

export const metadata: Metadata = {
  title: "WorkAnyTime | WorkforceConnect",
  description: "WorkAnyTime, powered by WorkforceConnect — flexible workforce availability, matching and shift scheduling."
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <html lang="en"><body><SessionProvider><LocalAssumeBanner />{children}</SessionProvider></body></html>;
}
