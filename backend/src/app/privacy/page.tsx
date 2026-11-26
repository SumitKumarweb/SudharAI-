export const metadata = { title: "Privacy Policy — SudharAI" };

export default function Privacy() {
  return (
    <div className="legal">
      <h1>Privacy Policy</h1>
      <p className="muted small">Last updated: 27 November 2026. Replace bracketed items before publishing, and have this reviewed by a lawyer.</p>
      <h2>What we collect</h2>
      <ul>
        <li><b>Account:</b> name and email from Google Sign-In.</li>
        <li><b>Study data:</b> target exam, exam date, daily hours, answers, time taken per question, and the results we calculate (weak topics, accuracy, streak).</li>
        <li><b>Device:</b> a random app-generated device ID and device model, used to keep your account active on one phone at a time.</li>
        <li><b>Doubt photos:</b> we process the photo to read the question and then discard it. We never store the image. We keep the question text and solution so the same question can be answered instantly next time.</li>
        <li><b>Payments:</b> Google Play processes payments. We receive a purchase token and the subscription status, never your card or UPI details.</li>
      </ul>
      <h2>How we use it</h2>
      <p>To run the app: diagnose mistakes, recommend practice, enforce plan limits, prevent abuse, and improve content quality.</p>
      <h2>AI processing</h2>
      <p>Question text and photos are sent to Google&apos;s Gemini API to generate solutions. We don&apos;t send your name or email with them.</p>
      <h2>Retention</h2>
      <p>AI usage logs are deleted automatically after 90 days. Your account and study data stay until you delete your account.</p>
      <h2>Your choices</h2>
      <p>Delete your account any time from <b>Profile → Delete Account</b> in the app, or via <a href="/delete-account">/delete-account</a>.</p>
      <h2>Contact</h2>
      <p>[support@sudharai.com] · [Company name and address]</p>
    </div>
  );
}
