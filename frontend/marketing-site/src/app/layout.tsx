import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  metadataBase: new URL("https://workanytime.org"),
  title: {
    default: "WorkAnyTime | Flexible hourly workforce, connected",
    template: "%s | WorkAnyTime"
  },
  description:
    "WorkAnyTime helps employers coordinate hourly staffing and helps workers find shifts that fit their skills and availability. Powered by WorkforceConnect.",
  applicationName: "WorkAnyTime",
  alternates: { canonical: "/" },
  openGraph: {
    type: "website",
    url: "https://workanytime.org",
    siteName: "WorkAnyTime",
    title: "The right people. The right shifts. Anytime.",
    description:
      "A simpler way to connect hourly workforce demand with skills, availability and shift opportunities."
  },
  twitter: {
    card: "summary_large_image",
    title: "WorkAnyTime",
    description: "The right people. The right shifts. Anytime."
  }
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
