export function ComingSoon({ title, text }: { title: string; text: string }) {
  return (
    <div className="flex h-full flex-col items-center justify-center text-center">
      <div className="text-6xl">☾</div>
      <h1 className="mt-4 text-2xl font-bold text-moon-50">{title}</h1>
      <p className="mt-2 max-w-sm text-moon-100/50">{text}</p>
    </div>
  );
}
